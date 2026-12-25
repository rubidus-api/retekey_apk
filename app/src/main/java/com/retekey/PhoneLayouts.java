package com.retekey;

import static com.retekey.LayoutKeys.COLUMNS;
import static com.retekey.LayoutKeys.backspaceKey;
import static com.retekey.LayoutKeys.commitKey;
import static com.retekey.LayoutKeys.enterKey;
import static com.retekey.LayoutKeys.layoutToggleKey;
import static com.retekey.LayoutKeys.letterPeriodKey;
import static com.retekey.LayoutKeys.rawKey;
import static com.retekey.LayoutKeys.shiftKey;
import static com.retekey.LayoutKeys.specialCharsKey;
import static com.retekey.LayoutKeys.tabKey;
import static com.retekey.LayoutKeys.vacatedCell;
import static com.retekey.LayoutPads.keypadCell;
import static com.retekey.LayoutPads.padCell;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import com.retekey.core.CheonjiinInterpreter;
import com.retekey.core.ControlKey;
import com.retekey.core.NaratgeulInterpreter;
import com.retekey.core.RawKey;
import com.retekey.core.SemanticInput;

/** The 12-key letter pages: Cheonjiin, Naratgeul and the kana flick, with their overlays. */
final class PhoneLayouts {
    private PhoneLayouts() {
    }

    private static final java.util.Map<PhoneOverlay, KeyboardLayout[]> CHEONJIIN_CACHE =
        new java.util.EnumMap<>(PhoneOverlay.class);

    private static final java.util.Map<PhoneOverlay, KeyboardLayout[]> NARATGEUL_CACHE =
        new java.util.EnumMap<>(PhoneOverlay.class);

    private static final java.util.Map<PhoneOverlay, KeyboardLayout[]> KANA_FLICK_CACHE =
        new java.util.EnumMap<>(PhoneOverlay.class);

    /** A 12-key page under an overlay: its cells as digits or the cursor cluster. */
    public static KeyboardLayout phone(KeyboardLayoutId id, PhoneOverlay overlay) {
        return phone(id, overlay, false);
    }

    /** The same, with Shift down — the Hangul pads and both overlays have a key for it. */
    public static KeyboardLayout phone(KeyboardLayoutId id, PhoneOverlay overlay, boolean shifted) {
        if (overlay == null) {
            throw new IllegalArgumentException("overlay must not be null");
        }
        if (id == KeyboardLayoutId.KO_CHEONJIIN) {
            synchronized (CHEONJIIN_CACHE) {
                KeyboardLayout[] pair = CHEONJIIN_CACHE.get(overlay);
                if (pair == null) {
                    pair = new KeyboardLayout[] {
                        cheonjiin(overlay, false), cheonjiin(overlay, true)};
                    CHEONJIIN_CACHE.put(overlay, pair);
                }
                return pair[shifted ? 1 : 0];
            }
        }
        if (id == KeyboardLayoutId.KO_NARATGEUL) {
            synchronized (NARATGEUL_CACHE) {
                KeyboardLayout[] pair = NARATGEUL_CACHE.get(overlay);
                if (pair == null) {
                    pair = new KeyboardLayout[] {
                        naratgeul(overlay, false), naratgeul(overlay, true)};
                    NARATGEUL_CACHE.put(overlay, pair);
                }
                return pair[shifted ? 1 : 0];
            }
        }
        if (id == KeyboardLayoutId.JA_FLICK) {
            boolean effectiveShift = overlay != PhoneOverlay.NONE && shifted;
            synchronized (KANA_FLICK_CACHE) {
                KeyboardLayout[] pair = KANA_FLICK_CACHE.get(overlay);
                if (pair == null) {
                    KeyboardLayout base = kanaFlick(overlay, false);
                    pair = new KeyboardLayout[] {
                        base, overlay == PhoneOverlay.NONE ? base : kanaFlick(overlay, true)};
                    KANA_FLICK_CACHE.put(overlay, pair);
                }
                return pair[effectiveShift ? 1 : 0];
            }
        }
        throw new IllegalArgumentException("not a 12-key layout: " + id);
    }

    // ---- Phone letter pages: the 12-key modes ----

    private static SoftwareKeySpec phoneKey(String id, String label, int span) {
        return SoftwareKeySpec.enabled(id, label, SemanticInput.text(label)).withColumnSpan(span);
    }

    private static SoftwareKeySpec cheonjiinKey(CheonjiinInterpreter.Key key, String label) {
        return phoneKey(
            "touch.cheonjiin." + key.name().toLowerCase(java.util.Locale.ROOT), label, 2);
    }

    /**
     * A 천지인 key with the keypad digit it holds. The ten Hangul keys sit where a phone keypad's
     * do — ㅣ ㆍ ㅡ across the top, then the consonant groups, then ㅇㅁ at the bottom — so they
     * carry 1 to 9 and 0, the same numbers those keys have always carried.
     */
    private static SoftwareKeySpec cheonjiinKey(
            CheonjiinInterpreter.Key key, String label, String hold) {
        return cheonjiinKey(key, label).withLongPress(hold);
    }

    private static SoftwareKeySpec naratgeulKey(NaratgeulInterpreter.Key key, String label,
            int span) {
        return phoneKey(
            "touch.naratgeul." + key.name().toLowerCase(java.util.Locale.ROOT), label, span);
    }

    /**
     * A 나랏글 key with the keypad character it holds. The page's twelve keys sit exactly where a
     * phone keypad's do, so they carry exactly what a phone keypad carries: 1-9 across the jamo,
     * 0 under ㅡ in the middle of the bottom row, and * and # either side of it.
     */
    private static SoftwareKeySpec naratgeulKey(NaratgeulInterpreter.Key key, String label,
            int span, String hold) {
        return naratgeulKey(key, label, span).withLongPress(hold);
    }

    /**
     * The modifier that owns this row's leftmost cell. Top to bottom: Tab, Alt, Meta, Ctrl —
     * flipped from the first arrangement (owner's request, 2026-08-30), so Ctrl, the most-used
     * of the four, sits nearest the thumb and beside the bottom row's own Ctrl.
     */
    private static SoftwareKeySpec phoneModifier(int row) {
        switch (row) {
            case 0:
                return tabKey();
            case 1:
                return SoftwareKeySpec.control("touch.modifier.alt", "Alt", ControlKey.ALT);
            case 2:
                return SoftwareKeySpec.control("touch.modifier.meta", "Meta", ControlKey.META);
            default:
                return SoftwareKeySpec.control("touch.modifier.ctrl", "Ctrl", ControlKey.CTRL);
        }
    }

    /**
     * 漢 on the 12-key pads, in the cell beside Ctrl. It is one of only three places Hanja
     * conversion can be reached from, so it belongs where Hangul is being typed — and nowhere else:
     * while an overlay has turned the pad into a keypad or a cursor cluster there is no reading in
     * front of the cursor to convert, so the cell is left empty there. Shift is not put here any
     * more: it is one cell up on both pages now, in the same place whatever the overlay, so
     * Shift+arrow selects from the cursor cluster without the key moving under the finger.
     */
    private static SoftwareKeySpec phoneHanjaKey(PhoneOverlay overlay) {
        if (overlay != PhoneOverlay.NONE) {
            return phoneGap("hanja", 1);
        }
        return SoftwareKeySpec.control("touch.phone.hanja", "漢", ControlKey.HANJA);
    }

    /** An empty cell: the column a 12-key page does not need, left blank rather than padded out. */
    static SoftwareKeySpec phoneGap(String id, int span) {
        return SoftwareKeySpec.disabled("touch.phone.gap." + id, " ").withColumnSpan(span);
    }

    /** 123: shows the phone keypad's digits on the pad's own keys; pressed again, the Hangul. */
    private static SoftwareKeySpec phoneDigitsToggleKey() {
        return SoftwareKeySpec.control(
            "touch.phone.overlay.digits", "123", ControlKey.PHONE_DIGITS);
    }

    /** Move: shows the cursor cluster on the pad's own keys; pressed again, the Hangul. */
    private static SoftwareKeySpec phoneNavToggleKey() {
        return SoftwareKeySpec.control(
            "touch.phone.overlay.nav", "Move", ControlKey.PHONE_NAV);
    }

    /**
     * The twelve overlay cells, in pad order (three per row, top to bottom). DIGITS is exactly
     * the phone keypad the long-presses already carry — 1..9, then * 0 # — so the overlay types
     * with a tap what a hold types today. NAV arranges the cursor cluster the way the pad page's
     * arrow mode does (Home ↑ PgUp / ← Ins → / End ↓ PgDn), so the two never disagree, and puts
     * Esc and Del on the bottom row where * and # would be.
     */
    static SoftwareKeySpec overlayPadCell(PhoneOverlay overlay, int cell) {
        if (overlay == PhoneOverlay.DIGITS) {
            return keypadCell(cell);
        }
        String[] labels = {
            "Home", "↑", "PgUp", "←", "Ins", "→", "End", "↓", "PgDn", "Esc", "Del", ""
        };
        RawKey[] keys = {
            RawKey.HOME, RawKey.UP, RawKey.PAGE_UP,
            RawKey.LEFT, RawKey.INSERT, RawKey.RIGHT,
            RawKey.END, RawKey.DOWN, RawKey.PAGE_DOWN,
            RawKey.ESCAPE, RawKey.FORWARD_DELETE, null
        };
        if (keys[cell] == null) {
            return phoneGap("nav", 2);
        }
        return rawKey("phone.nav." + cell, labels[cell], keys[cell]).withColumnSpan(2);
    }

    /** The two page keys that close a 12-key page's bottom row, one column each. */
    static List<SoftwareKeySpec> phoneBottomPageKeys() {
        return Arrays.asList(
            specialCharsKey(),
            layoutToggleKey()
        );
    }

    /**
     * The punctuation either side of ㅇㅁ on 천지인's bottom row, two columns each like the Hangul
     * keys around them, and behaving like them: the label holds both characters, tapping cycles
     * between them, and dragging left or right picks the one written on that side.
     */
    private static SoftwareKeySpec phoneCycleKey(String id, String characters) {
        return SoftwareKeySpec
            .enabled("touch.phone.cycle." + id, characters,
                SemanticInput.text(characters.substring(0, 1)))
            .withColumnSpan(2);
    }

    static SoftwareKeySpec phoneSpaceKey() {
        return SoftwareKeySpec
            .enabled("touch.text.space", "space", SemanticInput.text(" "))
            .withColumnSpan(2);
    }

    /** Puts one 12-key row together: the modifier, the row's own cells, and nothing else. */
    static List<SoftwareKeySpec> phoneRow(int row, SoftwareKeySpec... cells) {
        List<SoftwareKeySpec> keys = new ArrayList<>();
        keys.add(phoneModifier(row));
        keys.addAll(Arrays.asList(cells));
        return keys;
    }

    /**
     * 천지인: the vowel elements across the top, the grouped consonants below, and ㅇㅁ on the
     * bottom letter row. Ten Hangul keys leave the second column empty throughout.
     */
    private static KeyboardLayout cheonjiin(PhoneOverlay overlay, boolean shifted) {
        List<List<SoftwareKeySpec>> rows = new ArrayList<>(4);
        rows.add(phoneRow(0, phoneDigitsToggleKey(),
            padCell(overlay, 0, cheonjiinKey(CheonjiinInterpreter.Key.I, "ㅣ", PadHolds.digit(0))),
            padCell(overlay, 1, cheonjiinKey(CheonjiinInterpreter.Key.DOT, "ㆍ", PadHolds.digit(1))),
            padCell(overlay, 2, cheonjiinKey(CheonjiinInterpreter.Key.EU, "ㅡ", PadHolds.digit(2))),
            backspaceKey().withColumnSpan(2)));
        rows.add(phoneRow(1, phoneNavToggleKey(),
            padCell(overlay, 3, cheonjiinKey(CheonjiinInterpreter.Key.GIYEOK, "ㄱㅋ", PadHolds.digit(3))),
            padCell(overlay, 4, cheonjiinKey(CheonjiinInterpreter.Key.NIEUN, "ㄴㄹ", PadHolds.digit(4))),
            padCell(overlay, 5, cheonjiinKey(CheonjiinInterpreter.Key.DIGEUT, "ㄷㅌ", PadHolds.digit(5))),
            phoneSpaceKey()));
        rows.add(phoneRow(2, shiftKey(shifted),
            padCell(overlay, 6, cheonjiinKey(CheonjiinInterpreter.Key.BIEUP, "ㅂㅍ", PadHolds.digit(6))),
            padCell(overlay, 7, cheonjiinKey(CheonjiinInterpreter.Key.SIOT, "ㅅㅎ", PadHolds.digit(7))),
            padCell(overlay, 8, cheonjiinKey(CheonjiinInterpreter.Key.JIEUT, "ㅈㅊ", PadHolds.digit(8))),
            letterPeriodKey(),
            enterKey()));
        // ㅇㅁ sits under ㅅㅎ, Next on its left and ! ? on its right, with 漢 beside Tab. The
        // full stop and comma are on the key beside Enter, so this cell carries Next instead:
        // Shift took Next's old place above (the user's arrangement, 2026-09-16).
        List<SoftwareKeySpec> bottom = phoneRow(3, phoneHanjaKey(overlay),
            padCell(overlay, 9, commitKey().withColumnSpan(2)),
            padCell(overlay, 10, cheonjiinKey(CheonjiinInterpreter.Key.IEUNG, "ㅇㅁ", PadHolds.digit(10))),
            padCell(overlay, 11, phoneCycleKey("exclaim", "!?")));
        bottom.addAll(phoneBottomPageKeys());
        rows.add(bottom);
        return KeyboardLayout.of(KeyboardLayoutId.KO_CHEONJIIN, shifted, COLUMNS, rows);
    }

    /**
     * 나랏글: the consonant block and the vowels beside it, with ㅡ and the two transformation keys
     * on the bottom letter row. Twelve Hangul keys need the second column, so ㅡ takes it there.
     */
    private static KeyboardLayout naratgeul(PhoneOverlay overlay, boolean shifted) {
        List<List<SoftwareKeySpec>> rows = new ArrayList<>(4);
        rows.add(phoneRow(0, phoneDigitsToggleKey(),
            padCell(overlay, 0, naratgeulKey(NaratgeulInterpreter.Key.GIYEOK, "ㄱ", 2, PadHolds.digit(0))),
            padCell(overlay, 1, naratgeulKey(NaratgeulInterpreter.Key.NIEUN, "ㄴ", 2, PadHolds.digit(1))),
            padCell(overlay, 2, naratgeulKey(NaratgeulInterpreter.Key.A, "ㅏ", 2, PadHolds.digit(2))),
            backspaceKey().withColumnSpan(2)));
        rows.add(phoneRow(1, phoneNavToggleKey(),
            padCell(overlay, 3, naratgeulKey(NaratgeulInterpreter.Key.RIEUL, "ㄹ", 2, PadHolds.digit(3))),
            padCell(overlay, 4, naratgeulKey(NaratgeulInterpreter.Key.MIEUM, "ㅁ", 2, PadHolds.digit(4))),
            padCell(overlay, 5, naratgeulKey(NaratgeulInterpreter.Key.O, "ㅗ", 2, PadHolds.digit(5))),
            phoneSpaceKey()));
        // The cell above 漢 is Shift — the same place the Keypad and Arrows pages have it, and
        // where 천지인 now has it too. It used to be empty on the plain page and Shift only under
        // an overlay; the user asked for one Shift that is always in the same cell.
        rows.add(phoneRow(2, shiftKey(shifted),
            padCell(overlay, 6, naratgeulKey(NaratgeulInterpreter.Key.SIOT, "ㅅ", 2, PadHolds.digit(6))),
            padCell(overlay, 7, naratgeulKey(NaratgeulInterpreter.Key.IEUNG, "ㅇ", 2, PadHolds.digit(7))),
            padCell(overlay, 8, naratgeulKey(NaratgeulInterpreter.Key.I, "ㅣ", 2, PadHolds.digit(8))),
            letterPeriodKey(),
            enterKey()));
        List<SoftwareKeySpec> bottom = phoneRow(3, phoneHanjaKey(overlay),
            padCell(overlay, 9, naratgeulKey(NaratgeulInterpreter.Key.STROKE, "획", 2, PadHolds.digit(9))),
            padCell(overlay, 10, naratgeulKey(NaratgeulInterpreter.Key.EU, "ㅡ", 2, PadHolds.digit(10))),
            padCell(overlay, 11, naratgeulKey(NaratgeulInterpreter.Key.TWIN, "쌍", 2, PadHolds.digit(11))));
        bottom.addAll(phoneBottomPageKeys());
        rows.add(bottom);
        return KeyboardLayout.of(KeyboardLayoutId.KO_NARATGEUL, shifted, COLUMNS, rows);
    }

    /**
     * The Japanese 12-key flick pad, in the same frame as 천지인: the ten kana keys on the phone
     * cells, the ゛゜小 modifier and the cycling 、。？！ key on the bottom pad row beside わ, and
     * the same surround — toggles, space, Next, ⌫ ⏎ and the page keys. Flick-only, so a tap is
     * always the あ-column kana and every press is one character; the digits ride the holds the
     * way they do on every 12-key page.
     */
    private static KeyboardLayout kanaFlick(PhoneOverlay overlay, boolean shifted) {
        List<List<SoftwareKeySpec>> rows = new ArrayList<>(4);
        rows.add(phoneRow(0, phoneDigitsToggleKey(),
            padCell(overlay, 0, kanaKey(KanaFlick.Key.A, PadHolds.digit(0))),
            padCell(overlay, 1, kanaKey(KanaFlick.Key.KA, PadHolds.digit(1))),
            padCell(overlay, 2, kanaKey(KanaFlick.Key.SA, PadHolds.digit(2))),
            backspaceKey().withColumnSpan(2)));
        rows.add(phoneRow(1, phoneNavToggleKey(),
            padCell(overlay, 3, kanaKey(KanaFlick.Key.TA, PadHolds.digit(3))),
            padCell(overlay, 4, kanaKey(KanaFlick.Key.NA, PadHolds.digit(4))),
            padCell(overlay, 5, kanaKey(KanaFlick.Key.HA, PadHolds.digit(5))),
            phoneSpaceKey()));
        rows.add(phoneRow(2, commitKey(),
            padCell(overlay, 6, kanaKey(KanaFlick.Key.MA, PadHolds.digit(6))),
            padCell(overlay, 7, kanaKey(KanaFlick.Key.YA, PadHolds.digit(7))),
            padCell(overlay, 8, kanaKey(KanaFlick.Key.RA, PadHolds.digit(8))),
            letterPeriodKey(),
            enterKey()));
        List<SoftwareKeySpec> bottom = phoneRow(3,
            overlay == PhoneOverlay.NONE ? vacatedCell("kana") : shiftKey(shifted),
            padCell(overlay, 9, SoftwareKeySpec
                .control("touch.kana.modifier", "゛゜小", ControlKey.KANA_MODIFIER)
                .withColumnSpan(2)),
            padCell(overlay, 10, kanaKey(KanaFlick.Key.WA, PadHolds.digit(10))),
            padCell(overlay, 11, phoneCycleKey("kana-punct", "、。？！")));
        bottom.addAll(phoneBottomPageKeys());
        rows.add(bottom);
        return KeyboardLayout.of(KeyboardLayoutId.JA_FLICK, shifted, COLUMNS, rows);
    }

    /** One kana key: its tap character as label and text, the pad digit held under it. */
    private static SoftwareKeySpec kanaKey(KanaFlick.Key key, String digit) {
        return SoftwareKeySpec
            .enabled("touch.kana." + key.name().toLowerCase(java.util.Locale.ROOT),
                KanaFlick.tap(key), SemanticInput.text(KanaFlick.tap(key)))
            .withColumnSpan(2)
            .withLongPress(digit);
    }
}
