package com.retekey;

import java.util.List;
import com.retekey.core.CheonjiinInterpreter;

/** Puts a keyboard into a named state for the pictures in the READMEs and the manuals. */
final class KeyboardPreview {
    private KeyboardPreview() {
    }

    static void show(ReteKeyboardView view, String spec) {
        String[] parts = spec.split(":");
        view.unicodeEntry = false;
        view.phoneOverlay = PhoneOverlay.NONE;
        switch (parts[0]) {
            case "chars":
                view.page = ReteKeyboardView.Page.SPECIAL_CHARS;
                break;
            case "keys":
                view.page = ReteKeyboardView.Page.SPECIAL_KEYS;
                view.numpadMode = parts.length > 1 ? NumpadMode.valueOf(parts[1]) : NumpadMode.NUMBERS;
                break;
            case "menu":
                view.page = ReteKeyboardView.Page.MENU;
                break;
            case "unicode":
                view.unicodeEntry = true;
                // A picture of an empty pad says nothing about what it is for, so it is shown
                // mid-entry, on a character no keyboard hands you.
                view.unicodePreview = parts.length > 1 ? parts[1] : "U+2318   \u2318";
                break;
            case "phone":
                view.page = ReteKeyboardView.Page.LETTERS;
                view.letterLayoutId = KeyboardLayoutId.valueOf(parts[1]);
                view.phoneOverlay = parts.length > 2
                    ? PhoneOverlay.valueOf(parts[2]) : PhoneOverlay.NONE;
                break;
            case "shifted":
                // shifted:LAYOUT — the page with Shift down, for pictures of capitals.
                view.page = ReteKeyboardView.Page.LETTERS;
                view.letterLayoutId = KeyboardLayoutId.valueOf(parts[1]);
                view.modifiers.tapShiftForPreview();
                break;
            case "remote":
                // remote:LAYOUT[:shift] — the remote-desktop page wearing that layout's caps.
                view.page = ReteKeyboardView.Page.LETTERS;
                view.remoteDesktopMode = true;
                view.remoteDesktopPreview = true;
                view.remoteDesktopLayout = KeyboardLayoutId.valueOf(parts[1]);
                if (parts.length > 2) {
                    view.modifiers.tapShiftForPreview();
                }
                break;
            case "fiverow":
                // A five-row page — QWERTY with the digits row prepended via prependNumberRow —
                // at the same keyboard height, for the picture showing the geometry divides by
                // the row count rather than assuming four. The per-orientation numbers row option
                // ships this for letter layouts (making five-row letter layouts six rows).
                view.previewLayout = KeyboardLayouts.fiveRowDemo();
                break;
            case "echo": {
                // echo:LAYOUT:text[:choice][:opacity] — the box that shows what was just typed,
                // for pictures of it: the plain kind, the choosing kind, and a see-through one.
                view.page = ReteKeyboardView.Page.LETTERS;
                view.letterLayoutId = KeyboardLayoutId.valueOf(parts[1]);
                view.flashing = true;
                view.flashLabel = parts.length > 2 ? parts[2] : "가";
                view.flashFromChoice = parts.length > 3 && "choice".equals(parts[3]);
                view.echoBoxEnabled = true;
                if (parts.length > 4) {
                    view.echoBoxOpacity = EchoBoxSettings.clampOpacity(Integer.parseInt(parts[4]));
                }
                break;
            }
            case "guide": {
                // guide:LAYOUT:row:key[:DIRECTION] — the four-way guide a held flicking key
                // raises, for pictures. The finger is pretended down on that key.
                view.page = ReteKeyboardView.Page.LETTERS;
                view.letterLayoutId = KeyboardLayoutId.valueOf(parts[1]);
                ReteKeyboardView.Touch pretend = view.new Touch(-2, Integer.parseInt(parts[2]),
                    Integer.parseInt(parts[3]), view.gridSignature(), 0f, 0f);
                pretend.guideOpen = true;
                pretend.guideDirection = parts.length > 4
                    ? CheonjiinInterpreter.Flick.valueOf(parts[4]) : null;
                view.touches.put(-2, pretend);
                break;
            }
            case "hold": {
                // hold:LAYOUT:row:key:cand1,cand2,... — the strip a held key raises, for pictures.
                // The finger is pretended to be down on that key, not moved.
                view.page = ReteKeyboardView.Page.LETTERS;
                view.letterLayoutId = KeyboardLayoutId.valueOf(parts[1]);
                int row = Integer.parseInt(parts[2]);
                int keyIndex = Integer.parseInt(parts[3]);
                List<String> candidates = java.util.Arrays.asList(parts[4].split(","));
                KeyboardLayout layout = view.layout();
                SoftwareKeySpec key = layout.rows().get(row).get(keyIndex);
                ReteKeyboardView.Touch pretend = view.new Touch(
                    -1, row, keyIndex, view.gridSignature(), 0f, 0f);
                pretend.picker = HoldPicker.place(layout.columns(), row,
                    layout.startColumn(row, keyIndex), key.columnSpan(), candidates.size());
                pretend.pickerPreview = candidates;
                pretend.pickerIndex = parts.length > 5 ? Integer.parseInt(parts[5]) : 0;
                view.touches.put(-1, pretend);
                break;
            }
            default:
                view.page = ReteKeyboardView.Page.LETTERS;
                if (parts.length > 1) {
                    view.letterLayoutId = KeyboardLayoutId.valueOf(parts[1]);
                }
                break;
        }
    }
}
