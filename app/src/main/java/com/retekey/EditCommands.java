package com.retekey;

import android.view.inputmethod.InputConnection;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import com.retekey.core.DispatchResult;
import com.retekey.core.EditorBounds;
import com.retekey.core.ExecutionResult;
import com.retekey.core.KeyAction;
import com.retekey.core.KeyModifier;
import com.retekey.core.ProjectKeyEvent;
import com.retekey.core.RawKey;
import com.retekey.core.Scalars;
import com.retekey.core.SemanticInput;
import com.retekey.core.WordBoundary;

/**
 * Copy, cut, paste, undo and select — asked of the editor in whichever way this one understands: its
 * own menu actions, a terminal's typed text, or the chords a remote desktop forwards.
 */
final class EditCommands {
    private final ReteKeyImeService service;
    /** How far either side of the cursor a word is looked for. Longer than any word worth one. */
    private static final int WORD_LOOKAROUND = 64;

    /** How many code points a remote-desktop paste will type out before giving up. */
    private static final int REMOTE_PASTE_LIMIT = 2000;

    EditCommands(ReteKeyImeService service) {
        this.service = service;
    }

    /**
     * Selects the word the cursor is in. There is no context-menu id for it, so the keyboard reads
     * the text either side, asks {@link WordBoundary} where the word ends, and sets the selection
     * itself. Where the editor will not say where the cursor is, or there is no word touching it,
     * nothing happens — which is better than selecting the wrong thing.
     */
    void selectWordAroundCursor() {
        InputConnection inputConnection = service.getCurrentInputConnection();
        if (inputConnection == null || !service.mayReadEditorText()) {
            return;
        }
        if (service.inputProcessor.isComposing()) {
            service.finishComposingInEditor();
            service.inputProcessor.reset();
        }
        CharSequence before = inputConnection.getTextBeforeCursor(WORD_LOOKAROUND, 0);
        CharSequence after = inputConnection.getTextAfterCursor(WORD_LOOKAROUND, 0);
        WordBoundary word = WordBoundary.of(before, after);
        if (word.isEmpty()) {
            return;
        }
        EditorBounds bounds = service.sessionController.workingBounds();
        if (!bounds.hasSelection()) {
            // A terminal that never reports where the cursor is cannot be given an absolute
            // selection, and guessing one would select somewhere else entirely.
            return;
        }
        inputConnection.setSelection(
            Math.max(0, bounds.selectionLowerBound() - word.before),
            bounds.selectionUpperBound() + word.after);
    }

    /** Runs an editor context-menu command (copy/paste/undo) on the focused editor. */
    void performEditCommand(int contextMenuId) {
        if (service.notes.isWriting()) {
            // The note is where the user is editing; the app behind must not get the command.
            service.notes.flushNotepadComposition();
            service.notes.notepad.editCommand(contextMenuId);
            return;
        }
        // Paste is asked first, because the one editor kind that needs it most is the one that
        // does not look like a terminal to the classifier — an SSH client whose view reports a
        // cursor (issue #9, reopened). The rest of the terminal answers follow.
        if (contextMenuId == android.R.id.paste && pasteByTypingIntoATerminal()) {
            return;
        }
        if (editCommandInATerminal(contextMenuId)) {
            return;
        }
        if (editCommandAsRemoteChord(contextMenuId)) {
            return;
        }
        InputConnection inputConnection = service.getCurrentInputConnection();
        if (inputConnection == null) {
            return;
        }
        // The answer says the request reached the connection, not that the editor acted on it:
        // EditableInputConnection hands the action to its view and returns true regardless. So a
        // refusal cannot be seen from here, and the editors that refuse are caught before this by
        // name and by shape instead.
        inputConnection.performContextMenuAction(contextMenuId);
    }

    /** Types what is on Android's clipboard into the editor, as keystrokes; false when empty. */
    private boolean typeTheClipboard(String keyId) {
        String text = Scalars.sanitizeWellFormed(systemClipText());
        if (text == null || text.isEmpty()) {
            return false;
        }
        service.dispatchSoftwareInput(ProjectKeyEvent.softwareDown(keyId, SemanticInput.text(text)));
        return true;
    }

    /**
     * The bar's editing commands on a terminal, which has no selection and no buffer to act on:
     * only Paste means anything, and it means typing the clipboard out. The rest report that they
     * have nothing to work with rather than sending a chord that would do something else entirely.
     */
    private boolean editCommandInATerminal(int contextMenuId) {
        if (service.editorProfile == null || !service.editorProfile.capabilities().isTerminal()) {
            return false;
        }
        if (contextMenuId == android.R.id.paste) {
            return pasteByTypingIntoATerminal();
        }
        if (contextMenuId == android.R.id.copy || contextMenuId == android.R.id.cut
                || contextMenuId == android.R.id.selectAll) {
            service.showFunctionToast(service.getString(R.string.terminal_has_no_selection));
            return true;
        }
        return false;
    }

    /**
     * Paste in a terminal: the clipboard is typed out rather than sent as Ctrl+V.
     *
     * <p>A shell reads Ctrl+V as quoted-insert — the next character goes in literally — so the
     * paste did nothing at all in Termux and Termius (issue #9, and the owner's report of
     * 2026-09-16). A terminal has no clipboard of its own to ask for; what it has is a wire that
     * takes characters. So the keyboard reads Android's clipboard and types it, which is the same
     * road the clip list already uses and the same one every other key takes. Remote desktops keep
     * the chord: there Ctrl+V is a real paste, run by the operating system on the far side, and it
     * pastes what was copied there rather than what this phone holds.
     */
    private boolean pasteByTypingIntoATerminal() {
        if (service.editorProfile == null) {
            return false;
        }
        // A terminal by shape — no cursor to report, no buffer behind the connection — or a
        // terminal by name whose view happens to report a cursor and is therefore not classified
        // as one. An SSH client is the second kind: its field looks ordinary enough that the
        // context-menu paste is sent to it, and the editor does nothing with it, so nothing
        // arrives (issue #9, reopened 2026-09-19). Only this one road changes for those apps;
        // what a key types is still decided by the editor's shape, not by its name (§15.31).
        if (!service.editorProfile.capabilities().isTerminal()
                && !AndroidEditorProfileClassifier.isTerminal(service.editorPackage)) {
            return false;
        }
        return typeTheClipboard("touch.edit.paste.terminal");
    }

    /** What is on Android's clipboard as plain text, or null. */
    private String systemClipText() {
        CharSequence text = SystemClipboard.textOf(SystemClipboard.read(service));
        return text == null ? null : text.toString();
    }

    /**
     * On a remote-desktop editor the context-menu actions do nothing — the relay has no text
     * view behind its InputConnection — but it always forwards key events, so the commands
     * become the chords the far side already understands: Ctrl+A/C/X/Z/Y.
     */
    private boolean editCommandAsRemoteChord(int contextMenuId) {
        if (service.editorProfile == null || !service.editorProfile.capabilities().deleteByKeyEvents()) {
            return false;
        }
        if (service.editorProfile.capabilities().isTerminal()) {
            // Not a terminal's road. The bar's editing keys are actions, not keystrokes (the
            // user's rule, 2026-09-16): the chord a shell would get is a different thing
            // altogether — Ctrl+C interrupts the running command rather than copying anything,
            // and Ctrl+A goes to the start of the line. Anyone who wants the chord presses the
            // keyboard's own Ctrl with the letter, which is sent as the chord it looks like.
            return false;
        }
        RawKey letter = RemoteEditChords.letterFor(contextMenuId);
        if (letter == null) {
            return false;
        }
        service.dispatchSoftwareInput(ProjectKeyEvent.softwareDown(
            "touch.edit.remote.chord",
            SemanticInput.rawKey(letter, RemoteEditChords.modifiers())));
        return true;
    }

    /**
     * Word selection for a remote-desktop editor, where reading and setting a local selection
     * means nothing: the far side's own word-jump chords — Ctrl+Left to the word's start, then
     * Ctrl+Shift+Right across it.
     */
    boolean selectWordByRemoteChords() {
        if (service.editorProfile == null || !service.editorProfile.capabilities().isRemoteDesktop()) {
            return false;
        }
        service.dispatchSoftwareInput(ProjectKeyEvent.softwareDown(
            "touch.bar.word.remote",
            SemanticInput.rawKey(RawKey.LEFT, java.util.EnumSet.of(KeyModifier.CTRL))));
        service.dispatchSoftwareInput(ProjectKeyEvent.softwareDown(
            "touch.bar.word.remote",
            SemanticInput.rawKey(
                RawKey.RIGHT, java.util.EnumSet.of(KeyModifier.CTRL, KeyModifier.SHIFT))));
        return true;
    }

    /**
     * Multi-character text bound for a remote-desktop editor — a paste, a clip from the
     * clipboard panel, the date tile — is typed out one code point per commit, each in a batch
     * of its own. That is the shape the relay reliably forwards: what typing produces. A single
     * large commit is the shape it has been seen swallowing whole.
     */
    boolean splitTextForRemoteDesktop(ProjectKeyEvent event) {
        SemanticInput input = event.semanticInput();
        if (input == null || input.kind() != SemanticInput.Kind.TEXT) {
            return false;
        }
        if (service.editorProfile == null || !service.editorProfile.capabilities().isRemoteDesktop()) {
            return false;
        }
        String text = input.text();
        if (text == null || text.isEmpty() || text.codePointCount(0, text.length()) <= 1) {
            return false;
        }
        if (service.inputProcessor.isComposing()) {
            service.execute(service.dispatcher.dispatch(
                ProjectKeyEvent.softwareDown("remote.flush", SemanticInput.flush())));
        }
        service.hanja.hideHanjaCandidates();
        service.syncLatinComposer();
        int length = text.length();
        int typed = 0;
        int i = 0;
        while (i < length && typed < REMOTE_PASTE_LIMIT) {
            int end = text.offsetByCodePoints(i, 1);
            ExecutionResult r = service.execute(DispatchResult.handled(
                KeyAction.commitText(text.substring(i, end))));
            if (r == null || r.isFailure()) {
                service.showEditorFailure();
                return true;
            }
            i = end;
            typed++;
        }
        if (i < length) {
            service.showFunctionToast(service.getString(R.string.remote_paste_truncated));
        }
        return true;
    }

    /** Commits the current date and time as text, e.g. "2026. 12. 23.(월) 13:59". */
    void insertCurrentDate() {
        // SimpleDateFormat rather than java.time, which only exists from API 26.
        String stamp = new SimpleDateFormat("yyyy. MM. dd.(E) HH:mm", Locale.KOREAN)
            .format(new Date());
        service.dispatchSoftwareInput(
            ProjectKeyEvent.softwareDown("touch.menu.date", SemanticInput.text(stamp)));
    }
}
