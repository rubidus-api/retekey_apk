package com.retekey;

import android.view.KeyEvent;
import com.retekey.core.KeyModifier;
import com.retekey.core.ProjectKeyEvent;
import com.retekey.core.RawKey;
import com.retekey.core.RawKeyPhase;
import com.retekey.core.SemanticInput;

/**
 * The notepad while it is open: its panel, when its notes are written, and the keys — on screen and
 * physical — that type into it instead of into the app.
 */
final class NotepadController {
    private final ReteKeyImeService service;
    /** The notepad panel above the keyboard, or null when it is not open. */
    NotepadView notepad;

    /** Whether the open notepad read the stand-in store used before the first unlock. */
    private boolean notepadPredatesUnlock;

    /** The notepad's own composers: what is typed there is not going through the editor. */
    private final NotepadTyping notepadTyping = new NotepadTyping();

    /** Saves and forgets the notepad without rebuilding, for whoever rebuilds next. */
    private static final long NOTE_SAVE_DELAY_MS = 300;

    private final Runnable saveNotes = () -> {
        if (notepad != null) {
            storeNotes();
        }
    };

    NotepadController(ReteKeyImeService service) {
        this.service = service;
    }

    /** The notepad's own Latin composer for the current letter layout. */
    private NotepadTyping.Latin wantedNotepadLatin() {
        if (service.keyboardView == null) {
            return NotepadTyping.Latin.NONE;
        }
        switch (service.keyboardView.letterLayoutId()) {
            case VI_TELEX:
                return NotepadTyping.Latin.TELEX;
            case JA_ROMAJI:
                return NotepadTyping.Latin.ROMAJI;
            default:
                return NotepadTyping.Latin.NONE;
        }
    }

    /** Whether a note is open for writing, and so takes what is typed. */
    boolean isWriting() {
        return notepad != null && notepad.isWriting();
    }

    /** The menu's Memo key: opens the notepad over the app, or closes it again. */
    void toggleNotepad() {
        if (notepad != null) {
            closeNotepad();
            return;
        }
        if (waitsForUnlock()) {
            return;
        }
        // One panel at a time: clear any other panel so the notepad never sits invisible behind it.
        service.showPanel(ActivePanel.NOTEPAD, () -> {
            // Asked before the read: an unlock in between then joins the lists instead of replacing.
            notepadPredatesUnlock = !service.isUserUnlocked();
            notepad = new NotepadView(service, NoteStore.load(service));
        });
    }

    /** The owner's notes and kept clips stay shut on the lock screen; says so (RFC-0018 H3). */
    boolean waitsForUnlock() {
        if (!DeviceLock.isLocked(service)) {
            return false;
        }
        service.showFunctionToast(service.getString(R.string.panel_waits_for_unlock));
        return true;
    }

    private void storeNotes() {
        if (notepadPredatesUnlock && service.isUserUnlocked()) {
            // It was opened on the empty store that stands in until the first unlock: its list is
            // not the notes, and writing it whole would erase them (RFC-0018 H2).
            NoteStore.save(service, NoteStore.load(service).withNotesFrom(notepad.notes()));
        } else {
            NoteStore.save(service, notepad.notes());
        }
    }

    void closeNotepad() {
        if (service.panel == ActivePanel.NOTEPAD) {
            service.showPanel(ActivePanel.NONE);
        }
    }

    void putNotepadAway() {
        flushNotepadComposition();
        notepadTyping.reset();
        service.mainHandler.removeCallbacks(saveNotes);
        if (notepad != null) {
            storeNotes();
            notepad = null;
        }
    }

    /** Wires a freshly built panel to its store and its way out. */
    NotepadView buildNotepad() {
        final NotepadView panel = ReteKeyImeService.detached(notepad);
        panel.setOnClose(this::closeNotepad);
        // Every keystroke changes the note; the store is written once typing pauses, and at once
        // when the panel goes away (putNotepadAway), so a note is never lost to a hidden keyboard
        // (RFC-0014 F14).
        panel.setOnChanged(() -> {
            service.mainHandler.removeCallbacks(saveNotes);
            service.mainHandler.postDelayed(saveNotes, NOTE_SAVE_DELAY_MS);
        });
        // Send: the note goes into the app as typed input, the same road a key takes, so a
        // terminal or a remote desktop receives it like anything else the keyboard types.
        panel.setOnSendToApp(text -> {
            // The notepad takes every key while it is up, so it comes down first; then the note
            // goes out the road a key takes, which a terminal and a remote desktop understand.
            closeNotepad();
            service.dispatchSafeText("touch.note.send", text);
        });
        return panel;
    }

    /**
     * While a note is open the keys write into it rather than into the app behind. Everything the
     * notepad does not claim — the layout keys, the menu, the height keys — still reaches the
     * keyboard, because those are the keyboard's own controls rather than text.
     */
    boolean consumeForNotepad(ProjectKeyEvent event) {
        if (!isWriting()) {
            return false;
        }
        SemanticInput input = event == null ? null : event.semanticInput();
        if (input == null) {
            return false;
        }
        switch (input.kind()) {
            case JAMO:
                // A Latin word being composed settles before the syllable starts (RFC-0014 F8).
                notepadTyping.jamo(notepad, input.jamo());
                return true;
            case TEXT:
                notepadTyping.text(notepad, wantedNotepadLatin(), input.text());
                return true;
            case DELETE_BACKWARD:
                if (notepadTyping.backspaceLatin(notepad)) {
                    return true;
                }
                if (notepad.isComposing()) {
                    // Inside a syllable, backspace takes it apart rather than deleting it whole.
                    notepadTyping.backspaceHangul(notepad);
                    return true;
                }
                notepadTyping.reset();
                notepad.deleteBackward();
                return true;
            case PRIMARY_ACTION:
                flushNotepadComposition();
                notepad.newLine();
                return true;
            case FLUSH:
                flushNotepadComposition();
                return true;
            case RAW_KEY:
                consumeRawKeyForNotepad(input);
                return true;
            default:
                return false;
        }
    }

    boolean handleNotepadHardwareKey(int keyCode, KeyEvent event) {
        if (KeyEvent.isModifierKey(keyCode) || DeviceKeys.isDeviceKey(keyCode)) {
            return false;
        }
        if (keyCode == KeyEvent.KEYCODE_ESCAPE) {
            closeNotepad();
            return true;
        }
        RawKey raw = notepadRawKeyFor(keyCode, event.isCtrlPressed());
        if (raw != null) {
            java.util.EnumSet<KeyModifier> mods = java.util.EnumSet.noneOf(KeyModifier.class);
            if (event.isShiftPressed()) mods.add(KeyModifier.SHIFT);
            if (event.isCtrlPressed()) mods.add(KeyModifier.CTRL);
            if (event.isAltPressed()) mods.add(KeyModifier.ALT);
            if (event.isMetaPressed()) mods.add(KeyModifier.META);
            consumeRawKeyForNotepad(SemanticInput.rawKey(raw, mods));
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_ENTER || keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER) {
            flushNotepadComposition();
            notepad.newLine();
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_DEL) {
            consumeForNotepad(ProjectKeyEvent.softwareDown("hw.note.del",
                SemanticInput.deleteBackward()));
            return true;
        }
        ProjectKeyEvent projectEvent = KeyEventNormalizer.fromAndroid(
            keyCode, event, service.hardware.hardwareMapper);
        if (projectEvent.hasSemanticInput()) {
            consumeForNotepad(projectEvent);
        }
        return true;
    }

    private static RawKey notepadRawKeyFor(int keyCode, boolean ctrl) {
        switch (keyCode) {
            case KeyEvent.KEYCODE_DPAD_LEFT: return RawKey.LEFT;
            case KeyEvent.KEYCODE_DPAD_RIGHT: return RawKey.RIGHT;
            case KeyEvent.KEYCODE_DPAD_UP: return RawKey.UP;
            case KeyEvent.KEYCODE_DPAD_DOWN: return RawKey.DOWN;
            case KeyEvent.KEYCODE_MOVE_HOME: return RawKey.HOME;
            case KeyEvent.KEYCODE_MOVE_END: return RawKey.END;
            case KeyEvent.KEYCODE_PAGE_UP: return RawKey.PAGE_UP;
            case KeyEvent.KEYCODE_PAGE_DOWN: return RawKey.PAGE_DOWN;
            case KeyEvent.KEYCODE_TAB: return RawKey.TAB;
            case KeyEvent.KEYCODE_FORWARD_DEL: return RawKey.FORWARD_DELETE;
            default: break;
        }
        if (!ctrl) {
            return null;
        }
        switch (keyCode) {
            case KeyEvent.KEYCODE_A: return RawKey.A;
            case KeyEvent.KEYCODE_C: return RawKey.C;
            case KeyEvent.KEYCODE_V: return RawKey.V;
            case KeyEvent.KEYCODE_X: return RawKey.X;
            case KeyEvent.KEYCODE_Z: return RawKey.Z;
            case KeyEvent.KEYCODE_Y: return RawKey.Y;
            default: return null;
        }
    }

    /**
     * A raw key while a note is open — a Ctrl chord from the keys, an arrow or Home from the
     * action bar, a held Tab. Every one is the note's: before, they fell past it to the app behind,
     * so Ctrl+C copied from the app and the bar's arrows moved a cursor nobody could see. A key
     * the note has no use for is swallowed rather than sent on. A hold acts once and its release
     * does nothing, since nothing in the note stays pressed.
     */
    private void consumeRawKeyForNotepad(SemanticInput input) {
        if (input.rawKeyPhase() == RawKeyPhase.RELEASE) {
            return;
        }
        NotepadKeys.Command command = NotepadKeys.of(input.rawKey(), input.modifiers());
        if (command == NotepadKeys.Command.NONE) {
            return;
        }
        flushNotepadComposition();
        notepad.applyKey(command, NotepadKeys.extendsSelection(input.modifiers()));
        if (command == NotepadKeys.Command.COPY || command == NotepadKeys.Command.CUT) {
            service.clipboard.rememberClipSoon();
        }
    }

    /** Settles whatever syllable the notepad was building, so the next thing types after it. */
    void flushNotepadComposition() {
        notepadTyping.flush(notepad);
    }
}
