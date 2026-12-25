package com.retekey;

import android.view.KeyEvent;
import com.retekey.core.ProjectKeyEvent;
import com.retekey.core.RawKey;
import com.retekey.core.SemanticInput;
import com.retekey.core.UnicodeEntry;

/**
 * Typing a character by its code point: the digits so far, and the keys that add to them.
 */
final class CodePointController {
    private final ReteKeyImeService service;
    /** The code point being typed on the U+ key, or null when that entry is not open. */
    UnicodeEntry unicodeEntry;

    CodePointController(ReteKeyImeService service) {
        this.service = service;
    }

    /**
     * Converts a Hangul reading to Hanja: a live selection is converted whole, otherwise the
     * reading immediately before the cursor. Candidates are offered in the candidates strip; the
     * key is a no-op when nothing converts.
     */
    /**
     * Opens the code-point entry: type hex digits and the character they name appears as the one
     * candidate, with its U+ number beside it. Enter or the candidate commits it, Esc leaves.
     * Reached from the menu's Uni key or from a physical key the user has bound to it.
     */
    void startUnicodeEntry() {
        service.finishComposingInEditor();
        service.inputProcessor.reset();
        // With no keyboard built yet there are no keys for the pad to take the place of.
        service.showPanel(service.panelPlacement() == PanelPlacement.DOCKED
                && service.keyboardView != null
                ? ActivePanel.UNICODE_DOCKED : ActivePanel.UNICODE_FLOATING,
            () -> unicodeEntry = UnicodeEntry.empty());
        showUnicodeEntry();
    }

    /**
     * Shows what has been typed so far on the pad itself: the digits, and the character they name
     * once they name one. A window of its own put four characters of feedback somewhere other than
     * the keys producing them, which is the scattered thing this replaced.
     */
    private void showUnicodeEntry() {
        if (unicodeEntry == null) {
            return;
        }
        if (service.keyboardView == null) {
            return;
        }
        String character = unicodeEntry.character();
        service.keyboardView.setUnicodePreview(character == null
            ? unicodeEntry.display()
            : unicodeEntry.display() + "   " + character);
    }

    /** Feeds one character to the open entry. Returns false when the entry is not open. */
    private boolean feedUnicodeEntry(char typed) {
        if (unicodeEntry == null || !UnicodeEntry.isHexDigit(typed)) {
            return false;
        }
        unicodeEntry = unicodeEntry.append(typed);
        showUnicodeEntry();
        return true;
    }

    /**
     * Puts the character in the document and closes the entry; does nothing without one. Nothing
     * is typed while the digits are being entered — the code is a composition, and only this
     * finishes it — so Cancel can leave at any point with the document untouched.
     */
    private void commitUnicodeEntry() {
        String character = unicodeEntry == null ? null : unicodeEntry.character();
        endUnicodeEntry();
        if (character == null) {
            return;
        }
        service.dispatchSoftwareInput(
            ProjectKeyEvent.softwareDown("touch.menu.unicode", SemanticInput.text(character)));
    }

    /**
     * A physical key while the code-point entry is open. Hex digits build it, backspace takes one
     * back, Enter commits and Esc leaves — and the digits are claimed here rather than by the
     * candidate window's number keys, which would otherwise swallow 1 to 9.
     */
    boolean handleUnicodeKey(int keyCode, KeyEvent event) {
        switch (keyCode) {
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_NUMPAD_ENTER:
            case KeyEvent.KEYCODE_SPACE:
                commitUnicodeEntry();
                return true;
            case KeyEvent.KEYCODE_ESCAPE:
                endUnicodeEntry();
                return true;
            case KeyEvent.KEYCODE_DEL:
                unicodeEntry = unicodeEntry.backspace();
                showUnicodeEntry();
                return true;
            default:
                break;
        }
        int unicodeChar = event == null ? 0 : event.getUnicodeChar(0);
        return unicodeChar > 0 && feedUnicodeEntry((char) unicodeChar);
    }

    /**
     * An on-screen key while the entry is open. The same four answers as a physical key, so the
     * Uni key works with no hardware keyboard attached: the letters and the keypad both type hex.
     */
    boolean consumeForUnicodeEntry(ProjectKeyEvent event) {
        SemanticInput input = event == null ? null : event.semanticInput();
        if (input == null) {
            return false;
        }
        switch (input.kind()) {
            case TEXT: {
                String text = input.text();
                if (text.length() == 1 && UnicodeEntry.isHexDigit(text.charAt(0))) {
                    return feedUnicodeEntry(text.charAt(0));
                }
                if (" ".equals(text)) {
                    commitUnicodeEntry();
                    return true;
                }
                return false;
            }
            case DELETE_BACKWARD:
                unicodeEntry = unicodeEntry.backspace();
                showUnicodeEntry();
                return true;
            case PRIMARY_ACTION:
                commitUnicodeEntry();
                return true;
            case RAW_KEY:
                if (input.rawKey() == RawKey.ESCAPE) {
                    endUnicodeEntry();
                    return true;
                }
                return false;
            default:
                return false;
        }
    }

    void endUnicodeEntry() {
        // The docked pad gives the keys back; the floating one gives way to whatever was there
        // before, on the layout it was left on.
        if (service.panel.isUnicode()) {
            service.showPanel(ActivePanel.NONE);
        }
    }
}
