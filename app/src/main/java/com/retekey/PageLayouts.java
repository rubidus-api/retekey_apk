package com.retekey;

import static com.retekey.KeyboardLayouts.BASE_CACHE;
import static com.retekey.KeyboardLayouts.BASE_NUMBER_ROW_CACHE;
import static com.retekey.KeyboardLayouts.prependNumberRow;
import static com.retekey.LayoutKeys.COLUMNS;
import static com.retekey.LayoutKeys.backspaceKey;
import static com.retekey.LayoutKeys.bottomRow;
import static com.retekey.LayoutKeys.digit;
import static com.retekey.LayoutKeys.disabled;
import static com.retekey.LayoutKeys.enterKey;
import static com.retekey.LayoutKeys.fnKey;
import static com.retekey.LayoutKeys.numKey;
import static com.retekey.LayoutKeys.rawKey;
import static com.retekey.LayoutKeys.shiftKey;
import static com.retekey.LayoutKeys.text;
import static com.retekey.LayoutPads.fnRawKey;
import static com.retekey.LayoutPads.padCell;
import static com.retekey.LayoutPads.padLayerCell;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import com.retekey.core.ControlKey;
import com.retekey.core.RawKey;
import com.retekey.core.SemanticInput;

/** The pages that are not letters: symbols, special keys, the menu and the code-point pad. */
final class PageLayouts {
    private PageLayouts() {
    }

    private static final java.util.Map<NumpadMode, KeyboardLayout> SPECIAL_KEYS_CACHE =
        new java.util.EnumMap<>(NumpadMode.class);

    private static volatile KeyboardLayout charsCache;

    private static volatile KeyboardLayout menuCache;

    private static volatile KeyboardLayout unicodeEntryCache;

    /**
     * The pad the keyboard shows while a code point is being typed: the sixteen hex digits, a
     * backspace, an enter that commits, and an Esc that leaves. Without it the U+ key only worked
     * with a hardware keyboard attached — the letters page has no A-F to press as digits, and the
     * keypad page has no letters at all.
     */
    public static KeyboardLayout unicodeEntry() {
        KeyboardLayout cached = unicodeEntryCache;
        if (cached == null) {
            synchronized (BASE_CACHE) {
                cached = unicodeEntryCache;
                if (cached == null) {
                    cached = buildUnicodeEntry();
                    unicodeEntryCache = cached;
                }
            }
        }
        return cached;
    }

    /** The id of the strip that shows the code being typed; the view fills in its text. */
    public static final String UNICODE_DISPLAY_ID = "touch.uni.display";

    private static KeyboardLayout buildUnicodeEntry() {
        List<List<SoftwareKeySpec>> rows = new ArrayList<>(4);
        // The code and the character it names sit on the keyboard itself. A separate window for
        // four characters of feedback put the answer somewhere else than the question.
        rows.add(Arrays.asList(
            SoftwareKeySpec.disabled(UNICODE_DISPLAY_ID, "U+").withColumnSpan(10)));
        rows.add(Arrays.asList(
            digit("uni.1", "1"), digit("uni.2", "2"), digit("uni.3", "3"), digit("uni.4", "4"),
            digit("uni.5", "5"), digit("uni.6", "6"), digit("uni.7", "7"), digit("uni.8", "8"),
            digit("uni.9", "9"), digit("uni.0", "0")));
        // Everything else on one row: the six letters a hex code can also use, and the three ways
        // the entry ends. Two rows of keys is the whole pad — it was three, half of them the empty
        // cells left over from spacing a keyboard's worth of grid around sixteen digits.
        rows.add(Arrays.asList(
            digit("uni.a", "A"), digit("uni.b", "B"), digit("uni.c", "C"), digit("uni.d", "D"),
            digit("uni.e", "E"), digit("uni.f", "F"),
            // Named rather than drawn here: this pad says OK and Cancel in words, and a lone glyph
            // between them reads as a different kind of thing than it is.
            SoftwareKeySpec.enabled("touch.edit.backspace", "Bksp", SemanticInput.deleteBackward()),
            // Cancel leaves without typing anything and gives the previous keyboard back; OK is
            // the only thing that puts a character in the document.
            rawKey("uni.cancel", "Cancel", RawKey.ESCAPE),
            // The one key that puts a character in the document gets the width to say so.
            SoftwareKeySpec.enabled("touch.uni.ok", "OK", SemanticInput.primaryAction())
                .withColumnSpan(2)));
        return KeyboardLayout.of(KeyboardLayoutId.SPECIAL_CHARS, false, COLUMNS, rows);
    }

    public static KeyboardLayout specialChars() {
        KeyboardLayout cached = charsCache;
        if (cached == null) {
            synchronized (BASE_CACHE) {
                cached = charsCache;
                if (cached == null) {
                    cached = buildSpecialChars();
                    charsCache = cached;
                }
            }
        }
        return cached;
    }

    /** The symbols page, five rows high when the numbers row is on, like the letters it came from. */
    static KeyboardLayout specialChars(boolean numberRow) {
        if (!numberRow) {
            return specialChars();
        }
        synchronized (BASE_CACHE) {
            KeyboardLayout existing = BASE_NUMBER_ROW_CACHE.get(KeyboardLayoutId.SPECIAL_CHARS);
            if (existing == null) {
                existing = prependNumberRow(specialChars());
                BASE_NUMBER_ROW_CACHE.put(KeyboardLayoutId.SPECIAL_CHARS, existing);
            }
            return existing;
        }
    }

    /** The menu-and-functions page (reached by the ☰ menu key). */
    public static KeyboardLayout menu() {
        KeyboardLayout cached = menuCache;
        if (cached == null) {
            synchronized (BASE_CACHE) {
                cached = menuCache;
                if (cached == null) {
                    cached = buildMenu();
                    menuCache = cached;
                }
            }
        }
        return cached;
    }

    /** The special-keys page in a specific keypad/function mode. */
    public static KeyboardLayout specialKeys(NumpadMode mode) {
        if (mode == null) {
            throw new IllegalArgumentException("numpad mode must not be null");
        }
        synchronized (SPECIAL_KEYS_CACHE) {
            KeyboardLayout existing = SPECIAL_KEYS_CACHE.get(mode);
            if (existing == null) {
                existing = buildSpecialKeys(mode);
                SPECIAL_KEYS_CACHE.put(mode, existing);
            }
            return existing;
        }
    }

    // ---- Page 3: special characters ----

    private static KeyboardLayout buildSpecialChars() {
        List<List<SoftwareKeySpec>> rows = new ArrayList<>(4);
        // Each symbol holds the digit it shares a key with on a physical keyboard, so the row
        // reads as the number row it is and a digit is a long press away without changing page.
        rows.add(KeyboardLayout.row(
            text("bang", "!").withLongPress("1"), text("at", "@").withLongPress("2"),
            text("hash", "#").withLongPress("3"), text("dollar", "$").withLongPress("4"),
            text("percent", "%").withLongPress("5"), text("caret", "^").withLongPress("6"),
            text("amp", "&").withLongPress("7"), text("star", "*").withLongPress("8"),
            text("lparen", "(").withLongPress("9"), text("rparen", ")").withLongPress("0")
        ));
        rows.add(KeyboardLayout.row(
            text("backslash", "\\"), text("pipe", "|"), text("slash", "/"),
            text("lbracket", "["), text("rbracket", "]"), text("lbrace", "{"),
            text("rbrace", "}"), text("lt", "<"), text("gt", ">"),
            backspaceKey()
        ));
        rows.add(KeyboardLayout.row(
            shiftKey(false),
            // The two marks that punctuate a clause hold the two that end one.
            text("semicolon", ";").withLongPress(","), text("colon", ":").withLongPress("."),
            // The tilde sits on the backtick, which is the key a physical keyboard shifts it from.
            text("backtick", "`").withLongPress("~"),
            text("apostrophe", "'").withLongPress("="),
            text("quote", "\"").withLongPress("÷"),
            text("question", "?").withLongPress("×"),
            // Minus took the tilde's cell and its hold: a tap for minus, a hold for plus. The
            // pair a physical keyboard puts on one key sits side by side here, beside Enter
            // rather than at the far end of the row, and the underscore's hold is left empty.
            text("minus", "-").withLongPress("+"),
            text("underscore", "_"),
            enterKey()
        ));
        // The cell beside space was empty; Escape is the key this page had nowhere else to put.
        rows.add(bottomRow(rawKey("chars.esc", "Esc", RawKey.ESCAPE)));
        return KeyboardLayout.of(KeyboardLayoutId.SPECIAL_CHARS, false, COLUMNS, rows);
    }

    // ---- Page 4: special keys (keypad + special/function keys) ----

    private static KeyboardLayout buildSpecialKeys(NumpadMode mode) {
        List<List<SoftwareKeySpec>> rows = new ArrayList<>(4);
        if (mode == NumpadMode.FUNCTIONS) {
            rows.add(KeyboardLayout.row(
                rawKey("f11", "F11", RawKey.F11), rawKey("f12", "F12", RawKey.F12),
                disabled("f13", "F13"), disabled("f14", "F14"), disabled("f15", "F15"),
                numKey(), fnRawKey(0), fnRawKey(1), fnRawKey(2), rawKey("f10", "F10", RawKey.F10)
            ));
            rows.add(KeyboardLayout.row(
                disabled("brightup", "Br+"), disabled("brightdown", "Br−"),
                disabled("volup", "Vol+"), disabled("voldown", "Vol-"),
                disabled("mute", "Mute"),
                fnKey(), fnRawKey(3), fnRawKey(4), fnRawKey(5), backspaceKey()
            ));
            rows.add(KeyboardLayout.row(
                shiftKey(false),
                disabled("prevtrack", "Prev"), disabled("playpause", "Play"),
                disabled("nexttrack", "Next"),
                rawKey("search", "Fnd", RawKey.SEARCH), disabled("back", "Back"),
                fnRawKey(6), fnRawKey(7), fnRawKey(8), enterKey()
            ));
            rows.add(bottomRow(padLayerCell(mode)));
            return KeyboardLayout.of(KeyboardLayoutId.SPECIAL_KEYS, false, COLUMNS, rows);
        }

        rows.add(KeyboardLayout.row(
            rawKey("esc", "Esc", RawKey.ESCAPE), rawKey("prtsc", "Prt", RawKey.PRINT_SCREEN),
            rawKey("scrlk", "Scr", RawKey.SCROLL_LOCK), rawKey("pause", "Brk", RawKey.BREAK),
            SoftwareKeySpec.control("touch.key.hanja", "漢", ControlKey.HANJA), numKey(),
            padCell(mode, 0), padCell(mode, 1), padCell(mode, 2),
            // Number mode needs a 0 to type; the arrow/navigation mode keeps forward-delete here.
            mode == NumpadMode.NUMBERS
                ? digit("num.0", "0")
                : rawKey("del", "Del", RawKey.FORWARD_DELETE)
        ));
        rows.add(KeyboardLayout.row(
            // The right-hand modifiers are real latches now (2026-08-30): a tap arms for one
            // key, a hold locks — and the latch survives leaving this page, so the chord can be
            // finished with an ordinary letter on any layout. RSh is the chording Shift.
            SoftwareKeySpec.control("touch.key.ralt", "RAlt", ControlKey.ALT),
            SoftwareKeySpec.control("touch.key.rctrl", "RCt", ControlKey.CTRL),
            SoftwareKeySpec.control("touch.key.rshift", "RSh", ControlKey.RSHIFT),
            // Caps Lock where the dead Lang cell was, with Menu moved one to the right; the face
            // inverts while the lock is on, so the page says what state the editor is in.
            SoftwareKeySpec.control("touch.key.capslock", "Caps", ControlKey.CAPS_LOCK),
            rawKey("menu", "Menu", RawKey.MENU),
            fnKey(), padCell(mode, 3), padCell(mode, 4), padCell(mode, 5), backspaceKey()
        ));
        rows.add(KeyboardLayout.row(
            shiftKey(false), text("e", "e").withLongPress("_"),
            // The other half of each pair, where a keypad would have had room for both.
            text("plus", "+").withLongPress("*"), text("minus", "-").withLongPress("/"),
            // "=" was the only key in this row holding nothing; a colon is what shares a key with
            // it on a full keyboard, and it is what a time or a ratio needs.
            text("equals", "=").withLongPress(":"), text("period", ".").withLongPress(","),
            padCell(mode, 6), padCell(mode, 7), padCell(mode, 8), enterKey()
        ));
        rows.add(bottomRow(padLayerCell(mode)));
        return KeyboardLayout.of(KeyboardLayoutId.SPECIAL_KEYS, false, COLUMNS, rows);
    }

    // ---- Shared keys ----

    // ---- Menu page: settings, edit commands, height, and function placeholders ----

    private static KeyboardLayout buildMenu() {
        List<List<SoftwareKeySpec>> rows = new ArrayList<>(4);
        // The right half is the editing hand: the arrows in a cross with select-all at their
        // centre, copy/cut/paste down the near edge, the jump keys around them, and settings in
        // the corner where a thumb reaches without looking.
        rows.add(KeyboardLayout.row(
            menuControl("undo", "Undo", ControlKey.UNDO),
            menuControl("redo", "Redo", ControlKey.REDO),
            menuControl("date", "Date", ControlKey.INSERT_DATE),
            menuDisabled("emoji", "Emoji"),
            menuControl("clipboard", "Clip", ControlKey.CLIPBOARD),
            menuControl("copy", "Copy", ControlKey.COPY),
            menuRaw("cursor.home", "Home", RawKey.HOME),
            menuRaw("cursor.up", "↑", RawKey.UP),
            menuRaw("cursor.pageup", "PgUp", RawKey.PAGE_UP),
            menuRaw("cursor.insert", "Ins", RawKey.INSERT)
        ));
        rows.add(KeyboardLayout.row(
            menuControl("height.down", "Size−", ControlKey.HEIGHT_DOWN),
            menuControl("height.up", "Size+", ControlKey.HEIGHT_UP),
            menuControl("switchime", "Switch", ControlKey.SWITCH_IME),
            menuControl("manageime", "Manage", ControlKey.MANAGE_IME),
            menuControl("floating", "Flt", ControlKey.FLOATING_TOGGLE),
            menuControl("cut", "Cut", ControlKey.CUT),
            menuRaw("cursor.left", "←", RawKey.LEFT),
            menuControl("selectall", "SelA", ControlKey.SELECT_ALL),
            menuRaw("cursor.right", "→", RawKey.RIGHT),
            menuRaw("cursor.delete", "Del", RawKey.FORWARD_DELETE)
        ));
        rows.add(KeyboardLayout.row(
            menuDisabled("onehand.left", "1Hand"),
            // Where "Full" was reserved: the remote-desktop page (owner's request, 2026-11-18).
            menuControl("remote", "RDsk", ControlKey.REMOTE_DESKTOP),
            menuControl("theme", "Theme", ControlKey.THEME_CYCLE),
            menuControl("unicode", "Uni", ControlKey.UNICODE_INPUT),
            menuControl("notepad", "Memo", ControlKey.NOTEPAD),
            menuControl("paste", "Paste", ControlKey.PASTE),
            menuRaw("cursor.end", "End", RawKey.END),
            menuRaw("cursor.down", "↓", RawKey.DOWN),
            menuRaw("cursor.pagedown", "PgDn", RawKey.PAGE_DOWN),
            menuControl("settings", "Set", ControlKey.OPEN_SETTINGS)
        ));
        // The menu page reaches the letters with the layout key beside it, so this cell says
        // what the menu alone can start: the code-point entry.
        rows.add(bottomRow(menuControl("unicode.pad", "Uni", ControlKey.UNICODE_INPUT)));
        return KeyboardLayout.of(KeyboardLayoutId.MENU, false, COLUMNS, rows);
    }

    private static SoftwareKeySpec menuControl(String id, String label, ControlKey control) {
        return SoftwareKeySpec.control("touch.menu." + id, label, control);
    }

    private static SoftwareKeySpec menuDisabled(String id, String label) {
        return SoftwareKeySpec.disabled("touch.menu." + id, label);
    }

    private static SoftwareKeySpec menuRaw(String id, String label, RawKey rawKey) {
        return SoftwareKeySpec.enabled("touch.menu." + id, label, SemanticInput.rawKey(rawKey));
    }
}
