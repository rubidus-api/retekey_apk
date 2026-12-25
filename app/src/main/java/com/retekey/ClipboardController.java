package com.retekey;

import android.content.Context;
import android.os.Build;
import com.retekey.core.Scalars;

/**
 * The clipboard panel and what feeds it: the kept clips, the texts shared into the keyboard, and the
 * watch on Android's own clipboard.
 */
final class ClipboardController {
    private final ReteKeyImeService service;
    /** The clipboard panel while it is open, or null. */
    ClipboardPanelView clipboardPanel;

    /** What the keyboard remembers of what was cut and copied through it. */
    ClipHistory clips = ClipHistory.empty();

    /** Whether {@link #clips} has been read from storage yet — until then it is not the list. */
    boolean clipsLoaded;

    /**
     * A clip the user took off the list while it was still Android's clipboard. The keyboard reads
     * the clipboard every time it comes up, so without this the forgotten text would walk straight
     * back into the list the next time the keyboard was shown.
     */
    private final ForgottenClip forgottenClip = new ForgottenClip();

    /** Text shared into ReteKey, kept out of the system clipboard on purpose (issue #10). */
    StashHistory stash = StashHistory.empty();

    /** Settings key for {@link #followsTheSystemClipboard()}. */
    static final String KEY_FOLLOW_CLIPBOARD = "clipboard_follow";

    /** How long the editor is given to act on a cut or copy before the clipboard is read. */
    private static final int CLIP_READ_DELAY_MS = 120;

    /**
     * Anything copied anywhere joins the keyboard's clip list — not only what was copied through
     * the keyboard's own Copy. Before, the list and Android's clipboard were two different things:
     * a phrase copied in a browser never appeared in it (owner's report).
     */
    final android.content.ClipboardManager.OnPrimaryClipChangedListener systemClipChanged;

    ClipboardController(ReteKeyImeService service) {
        this.service = service;
        systemClipChanged = () -> service.mainHandler.post(() -> recordSystemClip(false));
    }

    /**
     * Reads what the cut or copy just put on the system clipboard, and remembers it.
     *
     * <p>A moment later, not at once: {@code performContextMenuAction} is a request to the editor,
     * and the clipboard is only what the editor made of it once it has acted. Nothing is remembered
     * from a password or otherwise sensitive field — a clipboard list is exactly the sort of place
     * those must not survive in.
     */
    void rememberClipSoon() {
        if (service.editorProfile.capabilities().isSensitive()) {
            return;
        }
        service.mainHandler.postDelayed(this::rememberCurrentClip, CLIP_READ_DELAY_MS);
    }

    private void rememberCurrentClip() {
        recordSystemClip(true);
    }

    /**
     * Adds what is on Android's clipboard to the keyboard's list. {@code fromThisField}: the copy
     * came from the field being typed in, whose own sensitivity then decides; otherwise the clip
     * came from elsewhere and only its own marking does — a password manager marks what it copies
     * as sensitive, and that is never kept.
     */
    private void recordSystemClip(boolean fromThisField) {
        if (!service.isUserUnlocked() || !followsTheSystemClipboard()) {
            // Before the first unlock there is no history to add to, and none is started.
            return;
        }
        try {
            android.content.ClipData data = SystemClipboard.read(service);
            if (data == null) {
                return;
            }
            CharSequence text = SystemClipboard.textOf(data);
            // The copying app's marking, the field being typed in and the one just left all
            // count: a copy made in a password field is not marked by the field (review R18).
            // Asked first and always: the guard remembers what it withholds, so a later
            // catch-up in an ordinary field does not keep it.
            boolean guardKeeps = service.clipGuard.mayKeep(
                text, isMarkedSensitive(data), android.os.SystemClock.uptimeMillis());
            boolean sensitive = !guardKeeps
                || (fromThisField && service.editorProfile.capabilities().isSensitive());
            // Re-read storage so edits from Settings are never overwritten by a stale cache.
            freshClips();
            String normalized = normalizedClip(text);
            if (forgottenClip.holdsBack(normalized)) {
                // Taken off the list on purpose while it is still on the clipboard: leave it off
                // until the clipboard moves on to something else.
                return;
            }
            ClipHistory before = clips;
            ClipHistory updated = clips.record(text, sensitive);
            if (updated != clips) {
                clips = updated;
                ClipStore.save(service, clips);
            }
            if (updated != before && clipboardPanel != null) {
                showPanelLists(clipboardPanel);
            }
        } catch (RuntimeException ignored) {
            // Reading the clipboard is best-effort: a ROM that refuses must not break Copy.
        }
    }

    private static String normalizedClip(CharSequence text) {
        if (text == null) {
            return null;
        }
        return Scalars.truncate(text.toString(), ClipHistory.MAX_LENGTH);
    }

    private String currentNormalizedSystemClip() {
        return normalizedClip(SystemClipboard.textOf(SystemClipboard.read(service)));
    }

    /** Whether the app that copied this marked it private (Android 13's sensitive-content flag). */
    private static boolean isMarkedSensitive(android.content.ClipData data) {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.N
            && ClipSensitivityCompat.isMarkedSensitive(data);
    }

    /** Opens the clipboard list, or closes it if it is already open. */
    void toggleClipboardPanel() {
        if (clipboardPanel != null) {
            closeClipboardPanel();
            return;
        }
        if (service.notes.waitsForUnlock()) {
            return;
        }
        // One panel at a time: clear any other panel so the clipboard never hides behind it.
        service.showPanel(ActivePanel.CLIPBOARD, this::fillClipboardPanel);
    }

    private void fillClipboardPanel() {
        clips = ClipStore.load(service);
        clipsLoaded = true;
        stash = StashStore.loadPruned(service);
        // What is on Android's clipboard now is the first thing anyone opening the list expects to
        // see, whether or not the keyboard was watching when it was copied.
        recordSystemClip(false);
        clipboardPanel = new ClipboardPanelView(service);
    }

    void closeClipboardPanel() {
        if (service.panel == ActivePanel.CLIPBOARD) {
            service.showPanel(ActivePanel.NONE);
        }
    }

    private void putOnSystemClipboard(String text) {
        // Typing the clip still works when the clipboard refuses it.
        SystemClipboard.put(service, "ReteKey", text);
    }

    ClipboardPanelView buildClipboardPanel() {
        final ClipboardPanelView panel = ReteKeyImeService.detached(clipboardPanel);
        panel.setListener(new ClipboardPanelView.Listener() {
            @Override
            public void onPaste(String text) {
                // The picked clip becomes the clipboard as well, so the app's own Paste and the
                // next paste elsewhere agree with what was just chosen.
                putOnSystemClipboard(text);
                service.dispatchSafeText("touch.bar.clip.paste", text);
                closeClipboardPanel();
            }

            @Override
            public void onPin(String text, boolean pinned) {
                clips = freshClips().setPinned(text, pinned);
                ClipStore.save(service, clips);
                showPanelLists(panel);
            }

            @Override
            public void onForget(String text) {
                forgottenClip.forget(normalizedClip(text));
                clips = freshClips().remove(text);
                ClipStore.save(service, clips);
                showPanelLists(panel);
            }

            @Override
            public void onClearAll() {
                forgottenClip.forget(currentNormalizedSystemClip());
                clips = freshClips().clearUnpinned();
                ClipStore.save(service, clips);
                showPanelLists(panel);
            }

            @Override
            public void onClose() {
                closeClipboardPanel();
            }

            @Override
            public void onTypeKept(String text) {
                // Typed, and only typed: what was shared into ReteKey never reaches the clipboard,
                // which is the whole reason someone shares it instead of copying it.
                service.dispatchSafeText("touch.stash.type", text);
                closeClipboardPanel();
            }

            @Override
            public void onForgetKept(String text) {
                stash = freshStash().remove(text);
                StashStore.save(service, stash);
                showPanelLists(panel);
            }

            @Override
            public void onClearKept() {
                stash = freshStash().clear();
                StashStore.save(service, stash);
                showPanelLists(panel);
            }
        });
        showPanelLists(panel);
        return panel;
    }

    /**
     * The clip list as the store has it now. A panel that was opened a while ago holds the list
     * as it was then, and writing that back erases anything recorded since — text shared into the
     * keyboard while the panel stayed open disappeared when an older item was forgotten from it
     * (review finding R19). Every change the panel makes starts from what is stored.
     */
    private ClipHistory freshClips() {
        clips = ClipStore.load(service);
        clipsLoaded = true;
        return clips;
    }

    /** The shared-text list as the store has it now; see {@link #freshClips()}. */
    private StashHistory freshStash() {
        stash = StashStore.loadPruned(service);
        return stash;
    }

    /** Both of the panel's lists, and whether the clipboard one is being followed at all. */
    private void showPanelLists(ClipboardPanelView panel) {
        panel.show(clips.clips(), stash.items(), followsTheSystemClipboard());
    }

    /**
     * Whether the keyboard reads Android's clipboard at all.
     *
     * <p>On by default, and the reason the clip list works. Off is for the user who would rather
     * the keyboard never looked: nothing copied anywhere is recorded, and text reaches the keyboard
     * only by being shared into it (issue #10).
     */
    private boolean followsTheSystemClipboard() {
        return service.viewPrefs()
            .getBoolean(KEY_FOLLOW_CLIPBOARD, true);
    }

    /**
     * Reads Android's clipboard whenever the keyboard comes up, and makes sure the watch on it is
     * still in place.
     *
     * <p>The listener alone is not enough. Android only lets an app read the clipboard while it has
     * focus or is the current keyboard, and several ROMs go further and stop delivering the change
     * to a keyboard that is not on screen — so a phrase copied in a browser could be invisible to
     * the list by the time the user reached the field they wanted to paste it into (owner's report,
     * twice). The moment the keyboard is shown is a moment it is allowed to look, and it is exactly
     * the moment after someone has copied something elsewhere and come here to use it. The read is
     * cheap and a repeat of the same text changes nothing, so doing it on every showing is free.
     *
     * <p>Re-registering costs nothing when the listener is still there — Android keeps one
     * registration per callback object — and restores it on a ROM that dropped it.
     */
    void catchUpWithTheSystemClipboard() {
        if (!followsTheSystemClipboard()) {
            return;
        }
        try {
            android.content.ClipboardManager manager = Compat.systemService(
                service, Context.CLIPBOARD_SERVICE, android.content.ClipboardManager.class);
            if (manager != null) {
                manager.removePrimaryClipChangedListener(systemClipChanged);
                manager.addPrimaryClipChangedListener(systemClipChanged);
            }
        } catch (RuntimeException ignored) {
            // A ROM that refuses the watch still gets the read below.
        }
        recordSystemClip(false);
    }
}
