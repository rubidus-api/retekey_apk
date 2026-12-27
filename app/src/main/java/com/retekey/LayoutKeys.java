package com.retekey;

import static com.retekey.KeyboardLayouts.bottomRowCellFor;

import java.util.ArrayList;
import java.util.List;
import com.retekey.core.ControlKey;
import com.retekey.core.RawKey;
import com.retekey.core.SemanticInput;
import com.retekey.core.SemanticJamo;

/** The keys every page shares, the grid they stand on, and the holds given to letters. */
final class LayoutKeys {
    private LayoutKeys() {
    }

    public static final int COLUMNS = 10;

    /**
     * Space is three columns wide. It took two until the menu key left the bottom row; rather
     * than leave a hole beside the biggest key on the keyboard, space took the cell.
     */
    public static final int SPACE_COLUMN_SPAN = 3;

    /**
     * The hold alternates for the letter pages, in three groups: the digits, the shifted number
     * row, and the punctuation. Their sizes are 10/9/7, which is exactly QWERTY's row shape — and
     * exactly Dvorak's 7/10/9 read in a different order, so the same three groups serve both
     * without any of them being split or padded.
     */
    static final String HOLD_DIGITS = "1234567890";

    static final String HOLD_SYMBOLS = "!@#$%^&*;";

    static final String HOLD_MARKS = "_-:='\"?";

    /** Ten letters, then nine, then seven: 2-beolsik and QWERTY. */
    static final String[] HOLDS_10_9_7 = {HOLD_DIGITS, HOLD_SYMBOLS, HOLD_MARKS};

    /** Seven, ten, nine: Dvorak, carrying the same three groups rotated to fit its rows. */
    static final String[] HOLDS_7_10_9 = {HOLD_MARKS, HOLD_DIGITS, HOLD_SYMBOLS};

    /** Nine, ten, seven: Colemak — the symbols up top, the digits on the home row, the marks below. */
    static final String[] HOLDS_9_10_7 = {HOLD_SYMBOLS, HOLD_DIGITS, HOLD_MARKS};

    /**
     * Ten, ten, six: AZERTY. The digits up top as ever; the home row has ten letters and the symbol
     * group nine, so m takes the apostrophe from the marks; the bottom row has six letters and
     * takes the first six marks.
     */
    static final String[] HOLDS_10_10_6 = {HOLD_DIGITS, HOLD_SYMBOLS + "'", HOLD_MARKS};

    /** Ten, ten, eight: BÉPO, whose third row has one letter more than there are marks. */
    static final String[] HOLDS_10_10_8 = {HOLD_DIGITS, HOLD_SYMBOLS + "'", HOLD_MARKS + "/"};

    /**
     * Tab. A tap types one, chording with whatever modifier is armed; a hold latches it down and
     * leaves it there until the next hold lets it up, which is the only way to hold a key on a
     * keyboard with no key to hold.
     */
    static SoftwareKeySpec tabKey() {
        return SoftwareKeySpec
            .enabled("touch.edit.tab", "Tab", SemanticInput.rawKey(RawKey.TAB))
            .withLongPressControl(ControlKey.TAB_HOLD);
    }

    /**
     * The globe: a tap moves to the next layout, a hold opens the menu page. The menu had a key
     * of its own and no longer needs one — it is opened rarely and from anywhere, which is what a
     * hold is for. The corner "m" says where the hold goes, since a control has no character of
     * its own to show there. Holding it used to reach 한자; that key still sits on the pad page.
     */
    static SoftwareKeySpec layoutToggleKey() {
        return SoftwareKeySpec
            .control("touch.layout.toggle", "\uD83C\uDF10", ControlKey.LAYOUT_TOGGLE)
            .withLongPressControl(ControlKey.MENU_LAYER)
            .withLongPressHint("m");
    }

    /** !#: a tap opens the symbols page, a hold opens the pad — marked "p" in the corner. */
    static SoftwareKeySpec specialCharsKey() {
        return SoftwareKeySpec
            .control("touch.layer.chars", "!#", ControlKey.SPECIAL_CHARS_LAYER)
            .withLongPressControl(ControlKey.SPECIAL_KEYS_LAYER)
            .withLongPressHint("p");
    }

    /**
     * Converts the reading before the cursor to Hanja. Labelled 漢 — the character for itself,
     * which is the shortest way to say what the key does and needs no translating.
     */
    static SoftwareKeySpec hanjaKey() {
        return SoftwareKeySpec.control("touch.key.hanja.letters", "漢", ControlKey.HANJA);
    }

    /** A cell left empty because the key that was in it moved onto another key's hold. */
    static SoftwareKeySpec vacatedCell(String id) {
        return SoftwareKeySpec.disabled("touch.gap." + id, " ");
    }

    /**
     * Ends the syllable being composed and starts the next one, without typing anything. It sits
     * on 천지인's bottom row, to the left of ㅇㅁ, where the full stop used to be: that punctuation
     * is on the key beside Enter, and the cell Next had is Shift's now.
     */
    static SoftwareKeySpec commitKey() {
        return SoftwareKeySpec
            .enabled("touch.phone.commit", "Next", SemanticInput.flush());
    }

    /** Adds the hold groups and the fixed bottom row to a page's three letter rows. */
    static KeyboardLayout letterPage(
        KeyboardLayoutId id,
        boolean shifted,
        List<List<SoftwareKeySpec>> letterRows,
        String[] groups
    ) {
        List<List<SoftwareKeySpec>> rows = new ArrayList<>(
            groups == null ? letterRows : withHolds(letterRows, groups));
        rows.add(bottomRow(bottomRowCellFor(id)));
        return KeyboardLayout.of(id, shifted, COLUMNS, rows);
    }

    static List<SoftwareKeySpec> bottomRow(SoftwareKeySpec layerKey) {
        return KeyboardLayout.row(
            SoftwareKeySpec.control("touch.modifier.ctrl", "Ctrl", ControlKey.CTRL),
            SoftwareKeySpec.control("touch.modifier.meta", "Meta", ControlKey.META),
            SoftwareKeySpec.control("touch.modifier.alt", "Alt", ControlKey.ALT),
            tabKey(),
            SoftwareKeySpec
                .enabled("touch.text.space", "space", SemanticInput.text(" "))
                .withColumnSpan(SPACE_COLUMN_SPAN),
            layerKey,
            specialCharsKey(),
            layoutToggleKey()
        );
    }

    /** The in-page return key ("영문자" position); distinct id from the shared bottom-row one. */

    static SoftwareKeySpec numKey() {
        return SoftwareKeySpec.control("touch.numpad.numlock", "Num", ControlKey.NUMLOCK);
    }

    static SoftwareKeySpec fnKey() {
        return SoftwareKeySpec.control("touch.numpad.fnlock", "Fn", ControlKey.FUNCTION_LOCK);
    }

    static SoftwareKeySpec shiftKey(boolean active) {
        return SoftwareKeySpec.control(
            "touch.modifier.shift", active ? "⇧•" : "⇧", ControlKey.SHIFT);
    }

    static SoftwareKeySpec enterKey() {
        return SoftwareKeySpec.enabled("touch.edit.enter", "⏎", SemanticInput.primaryAction());
    }

    static SoftwareKeySpec backspaceKey() {
        return SoftwareKeySpec.enabled("touch.edit.backspace", "⌫", SemanticInput.deleteBackward());
    }

    /** Gives each row its own group of alternates, laid over that row's letter keys in order. */
    static List<List<SoftwareKeySpec>> withHolds(
        List<List<SoftwareKeySpec>> rows,
        String[] groups
    ) {
        List<List<SoftwareKeySpec>> held = new ArrayList<>(rows.size());
        for (int rowIndex = 0; rowIndex < rows.size(); rowIndex++) {
            List<SoftwareKeySpec> updated = new ArrayList<>(rows.get(rowIndex));
            String group = rowIndex < groups.length ? groups[rowIndex] : "";
            int next = 0;
            for (int i = 0; i < updated.size(); i++) {
                SoftwareKeySpec key = updated.get(i);
                if (!takesHold(key) || next >= group.length()) {
                    continue;
                }
                updated.set(i, key.withLongPress(String.valueOf(group.charAt(next++))));
            }
            held.add(updated);
        }
        return held;
    }

    /** A key takes an alternate when it types a letter and does not already carry one. */
    private static boolean takesHold(SoftwareKeySpec key) {
        if (key.isControl() || !key.enabled() || key.hasLongPress() || key.hasLongPressControl()) {
            return false;
        }
        SemanticInput input = key.semanticInput();
        if (input == null) {
            return false;
        }
        return input.kind() == SemanticInput.Kind.TEXT || input.kind() == SemanticInput.Kind.JAMO;
    }

    static SoftwareKeySpec letterPeriodKey() {
        return SoftwareKeySpec
            .enabled("touch.text.period", ".", SemanticInput.text("."))
            .withLongPress(",");
    }

    static SoftwareKeySpec text(String id, String label) {
        return SoftwareKeySpec.enabled("touch.sym." + id, label, SemanticInput.text(label));
    }

    static SoftwareKeySpec digit(String id, String value) {
        return SoftwareKeySpec.enabled("touch.sym." + id, value, SemanticInput.text(value));
    }

    static SoftwareKeySpec rawKey(String id, String label, RawKey key) {
        return SoftwareKeySpec.enabled("touch.key." + id, label, SemanticInput.rawKey(key));
    }

    static SoftwareKeySpec disabled(String id, String label) {
        return SoftwareKeySpec.disabled("touch.key." + id, label);
    }

    static SoftwareKeySpec letter(String lowercase, boolean shifted) {
        return letter(lowercase, shifted, java.util.Locale.ROOT);
    }

    /** A letter key whose capital is made in {@code locale} — Turkish turns i into İ. */
    static SoftwareKeySpec letter(String lowercase, boolean shifted, java.util.Locale locale) {
        String label = shifted ? capital(lowercase, locale) : lowercase;
        return SoftwareKeySpec.enabled("touch.en." + lowercase, label, SemanticInput.text(label));
    }

    /**
     * The one-character capital of a letter. Java's upper-casing of ß is "SS"; the keyboard wants
     * the capital letter ẞ, which German orthography has had since 2017.
     */
    static String capital(String lowercase, java.util.Locale locale) {
        if ("ß".equals(lowercase)) {
            return "ẞ";
        }
        return lowercase.toUpperCase(locale);
    }

    static SoftwareKeySpec consonant(String id, String label, int index) {
        return SoftwareKeySpec.enabled(
            "touch.ko2." + id, label, SemanticInput.jamo(SemanticJamo.contextualConsonant(index)));
    }

    static SoftwareKeySpec vowel(String id, String label, int index) {
        return SoftwareKeySpec.enabled(
            "touch.ko2." + id, label, SemanticInput.jamo(SemanticJamo.vowel(index)));
    }
}
