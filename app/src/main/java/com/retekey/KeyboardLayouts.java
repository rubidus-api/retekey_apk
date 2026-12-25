package com.retekey;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import com.retekey.core.CheonjiinInterpreter;
import com.retekey.core.ControlKey;
import com.retekey.core.LatinAccents;
import com.retekey.core.NaratgeulInterpreter;
import com.retekey.core.RawKey;
import com.retekey.core.SemanticInput;
import com.retekey.core.SemanticJamo;

/**
 * The four touch pages on one orthogonal ten-column grid:
 *
 * <ol>
 *   <li>English QWERTY;</li>
 *   <li>Korean 2-beolsik;</li>
 *   <li>special characters (reached by holding the period);</li>
 *   <li>special keys — the keypad plus special/function keys (reached by the {@code pad} key),
 *       with Num and Fn variants.</li>
 * </ol>
 *
 * The two letter pages share their cells so a key keeps its position across a language switch. Every
 * key occupies one column except the space bar, which spans three. The bottom row is shared; only
 * its layer key differs (`pad` on the letter/char pages, a return key on the special-keys page).
 */
public final class KeyboardLayouts {
    public static final int COLUMNS = 10;
    /**
     * Space is three columns wide. It took two until the menu key left the bottom row; rather
     * than leave a hole beside the biggest key on the keyboard, space took the cell.
     */
    public static final int SPACE_COLUMN_SPAN = 3;

    // The keypad occupies columns 6-8; column 9 is the 0 / Enter / Backspace strip.
    private static final String[] DIGIT_CELLS = {"7", "8", "9", "4", "5", "6", "1", "2", "3"};
    private static final String[] ARROW_CELLS = {
        "Home", "↑", "PgUp", "←", "Ins", "→", "End", "↓", "PgDn"
    };
    private static final RawKey[] ARROW_KEYS = {
        RawKey.HOME, RawKey.UP, RawKey.PAGE_UP,
        RawKey.LEFT, RawKey.INSERT, RawKey.RIGHT,
        RawKey.END, RawKey.DOWN, RawKey.PAGE_DOWN
    };
    private static final String[] FUNCTION_CELLS = {
        "F7", "F8", "F9", "F4", "F5", "F6", "F1", "F2", "F3"
    };
    private static final RawKey[] FUNCTION_KEYS = {
        RawKey.F7, RawKey.F8, RawKey.F9,
        RawKey.F4, RawKey.F5, RawKey.F6,
        RawKey.F1, RawKey.F2, RawKey.F3
    };

    /**
     * The hold alternates for the letter pages, in three groups: the digits, the shifted number
     * row, and the punctuation. Their sizes are 10/9/7, which is exactly QWERTY's row shape — and
     * exactly Dvorak's 7/10/9 read in a different order, so the same three groups serve both
     * without any of them being split or padded.
     */
    private static final String HOLD_DIGITS = "1234567890";
    private static final String HOLD_SYMBOLS = "!@#$%^&*;";
    /** What the numbers row holds, digit by digit: what Shift makes of it on a US keyboard. */
    private static final String NUMBER_ROW_HOLDS = "!@#$%^&*()";
    private static final String HOLD_MARKS = "_-:='\"?";

    /** Ten letters, then nine, then seven: 2-beolsik and QWERTY. */
    private static final String[] HOLDS_10_9_7 = {HOLD_DIGITS, HOLD_SYMBOLS, HOLD_MARKS};
    /** Seven, ten, nine: Dvorak, carrying the same three groups rotated to fit its rows. */
    private static final String[] HOLDS_7_10_9 = {HOLD_MARKS, HOLD_DIGITS, HOLD_SYMBOLS};
    /** Nine, ten, seven: Colemak — the symbols up top, the digits on the home row, the marks below. */
    private static final String[] HOLDS_9_10_7 = {HOLD_SYMBOLS, HOLD_DIGITS, HOLD_MARKS};
    /**
     * Ten, ten, six: AZERTY. The digits up top as ever; the home row has ten letters and the symbol
     * group nine, so m takes the apostrophe from the marks; the bottom row has six letters and
     * takes the first six marks.
     */
    private static final String[] HOLDS_10_10_6 = {HOLD_DIGITS, HOLD_SYMBOLS + "'", HOLD_MARKS};

    private static final java.util.Map<KeyboardLayoutId, KeyboardLayout> BASE_CACHE =
        new java.util.EnumMap<>(KeyboardLayoutId.class);
    private static final java.util.Map<KeyboardLayoutId, KeyboardLayout> SHIFTED_CACHE =
        new java.util.EnumMap<>(KeyboardLayoutId.class);
    private static final java.util.Map<KeyboardLayoutId, KeyboardLayout> BASE_NUMBER_ROW_CACHE =
        new java.util.EnumMap<>(KeyboardLayoutId.class);
    private static final java.util.Map<KeyboardLayoutId, KeyboardLayout> SHIFTED_NUMBER_ROW_CACHE =
        new java.util.EnumMap<>(KeyboardLayoutId.class);
    private static final List<SoftwareKeySpec> NUMBER_ROW = buildNumberRow();
    private static final java.util.Map<NumpadMode, KeyboardLayout> SPECIAL_KEYS_CACHE =
        new java.util.EnumMap<>(NumpadMode.class);
    private static final java.util.Map<PhoneOverlay, KeyboardLayout[]> CHEONJIIN_CACHE =
        new java.util.EnumMap<>(PhoneOverlay.class);
    private static final java.util.Map<PhoneOverlay, KeyboardLayout[]> NARATGEUL_CACHE =
        new java.util.EnumMap<>(PhoneOverlay.class);
    private static final java.util.Map<PhoneOverlay, KeyboardLayout[]> KANA_FLICK_CACHE =
        new java.util.EnumMap<>(PhoneOverlay.class);
    private static volatile KeyboardLayout charsCache;
    private static volatile KeyboardLayout menuCache;
    private static volatile KeyboardLayout unicodeEntryCache;

    private KeyboardLayouts() {
    }

    public static KeyboardLayout of(KeyboardLayoutId id, boolean shifted) {
        return of(id, shifted, false);
    }

    /**
     * Returns {@code id} in the requested shift state, with an optional row of digits (1–0) as its
     * first row on pages that support it ({@link #supportsNumberRow(KeyboardLayoutId)}): a four-row
     * page becomes a five-row one, inside the height the keyboard already has.
     * Built-in layouts drop redundant single ASCII digit holds (0–9) when the row is shown.
     */
    public static KeyboardLayout of(KeyboardLayoutId id, boolean shifted, boolean numberRow) {
        if (id == null) {
            throw new IllegalArgumentException("layout id must not be null");
        }
        boolean effectiveNumberRow = numberRow && supportsNumberRow(id);
        switch (id) {
            case ETC_USER:
                return userPage(shifted, effectiveNumberRow);
            case SPECIAL_CHARS:
                return specialChars(effectiveNumberRow);
            case MENU:
                return menu();
            case SPECIAL_KEYS:
                return specialKeys(NumpadMode.NUMBERS);
            case KO_CHEONJIIN:
                return phone(KeyboardLayoutId.KO_CHEONJIIN, PhoneOverlay.NONE, shifted);
            case KO_NARATGEUL:
                return phone(KeyboardLayoutId.KO_NARATGEUL, PhoneOverlay.NONE, shifted);
            case JA_FLICK:
                return phone(KeyboardLayoutId.JA_FLICK, PhoneOverlay.NONE, false);
            default:
                return cached(id, shifted, effectiveNumberRow);
        }
    }

    /**
     * Whether {@code id} is a ten-column typing page that can have the numbers row. The symbols page
     * is one: going to it and back must not move the rows under the thumbs.
     */
    static boolean supportsNumberRow(KeyboardLayoutId id) {
        if (id == null) {
            return false;
        }
        switch (id) {
            case SPECIAL_KEYS:
            case MENU:
            case PAD_ARROWS:
            case PAD_KEYPAD:
            case KO_CHEONJIIN:
            case KO_NARATGEUL:
            case JA_FLICK:
                return false;
            default:
                return true;
        }
    }

    private static List<SoftwareKeySpec> buildNumberRow() {
        SoftwareKeySpec[] keys = new SoftwareKeySpec[HOLD_DIGITS.length()];
        for (int i = 0; i < HOLD_DIGITS.length(); i++) {
            String value = String.valueOf(HOLD_DIGITS.charAt(i));
            // Held, a digit types its symbol: a press that rests a little must not type it twice.
            keys[i] = digit("row." + value, value)
                .withLongPress(String.valueOf(NUMBER_ROW_HOLDS.charAt(i)));
        }
        return KeyboardLayout.row(keys);
    }

    static KeyboardLayout prependNumberRow(KeyboardLayout base) {
        boolean stripAsciiDigitHolds = base.id() != KeyboardLayoutId.ETC_USER;
        List<List<SoftwareKeySpec>> rows = new ArrayList<>(base.rows().size() + 1);
        rows.add(NUMBER_ROW);
        for (List<SoftwareKeySpec> row : base.rows()) {
            rows.add(stripAsciiDigitHolds ? withoutAsciiDigitHolds(row) : row);
        }
        return KeyboardLayout.of(base.id(), base.shifted(), base.columns(), rows);
    }

    private static List<SoftwareKeySpec> withoutAsciiDigitHolds(List<SoftwareKeySpec> row) {
        List<SoftwareKeySpec> updated = null;
        for (int i = 0; i < row.size(); i++) {
            SoftwareKeySpec key = row.get(i);
            if (holdsSingleAsciiDigit(key)) {
                if (updated == null) {
                    updated = new ArrayList<>(row);
                }
                updated.set(i, key.withoutLongPress());
            }
        }
        return updated == null ? row : KeyboardLayout.row(updated.toArray(new SoftwareKeySpec[0]));
    }

    private static boolean holdsSingleAsciiDigit(SoftwareKeySpec key) {
        List<String> texts = key.longPressTexts();
        if (texts.size() != 1) {
            return false;
        }
        String text = texts.get(0);
        return text.length() == 1 && text.charAt(0) >= '0' && text.charAt(0) <= '9';
    }

    private static KeyboardLayout cached(
        KeyboardLayoutId id, boolean shifted, boolean numberRow
    ) {
        boolean effectiveShift = shifted && hasShiftedVariant(id);
        java.util.Map<KeyboardLayoutId, KeyboardLayout> cache = numberRow
            ? (effectiveShift ? SHIFTED_NUMBER_ROW_CACHE : BASE_NUMBER_ROW_CACHE)
            : (effectiveShift ? SHIFTED_CACHE : BASE_CACHE);
        synchronized (BASE_CACHE) {
            KeyboardLayout existing = cache.get(id);
            if (existing == null) {
                if (numberRow) {
                    java.util.Map<KeyboardLayoutId, KeyboardLayout> baseCache =
                        effectiveShift ? SHIFTED_CACHE : BASE_CACHE;
                    KeyboardLayout base = baseCache.get(id);
                    if (base == null) {
                        base = build(id, effectiveShift);
                        baseCache.put(id, base);
                    }
                    existing = prependNumberRow(base);
                } else {
                    existing = build(id, effectiveShift);
                }
                cache.put(id, existing);
            }
            return existing;
        }
    }

    private static boolean hasShiftedVariant(KeyboardLayoutId id) {
        switch (id) {
            case HE_STANDARD:
            case FA_ISIRI:
            case TH_PATTACHOTE:
            case TH_KEDMANEE:
            case HI_INSCRIPT:
            case AR_101:
            case UR_PHONETIC:
            case KA_QWERTY:
            case JA_FLICK:
                return false;
            default:
                return true;
        }
    }

    private static KeyboardLayout build(KeyboardLayoutId id, boolean shifted) {
        switch (id) {
            case EN_QWERTY:
                return english(shifted);
            case EN_DVORAK:
                return dvorak(shifted);
            case EN_COLEMAK:
                return colemak(shifted);
            case ES_QWERTY:
                return spanish(shifted);
            case PT_QWERTY:
                return latinQwertyShape(KeyboardLayoutId.PT_QWERTY, shifted,
                    "qwertyuiop", "asdfghjkl", "zxcvbnm", "çãõáéíóúâê",
                    LatinAccents.PORTUGUESE, java.util.Locale.ROOT);
            case IT_QWERTY:
                return qwertyWithAccents(KeyboardLayoutId.IT_QWERTY, shifted, LatinAccents.ITALIAN);
            case PL_QWERTY:
                return latinQwertyShape(KeyboardLayoutId.PL_QWERTY, shifted,
                    "qwertyuiop", "asdfghjkl", "zxcvbnm", "ąćęłńóśźż„",
                    LatinAccents.POLISH, java.util.Locale.ROOT);
            case VI_TELEX:
                return qwertyWithAccents(KeyboardLayoutId.VI_TELEX, shifted, LatinAccents.VIETNAMESE);
            case DE_QWERTZ:
                return german(shifted);
            case TR_F:
                return turkishF(shifted);
            case TR_QWERTY:
                return turkish(shifted);
            case FR_AZERTY:
                return french(shifted);
            case EL_QWERTY:
                return greek(shifted);
            case HE_STANDARD:
                return hebrew();
            case FA_ISIRI:
                return persian();
            case TH_PATTACHOTE:
                return thaiPattachote();
            case TH_KEDMANEE:
                return thai();
            case HI_INSCRIPT:
                return hindi();
            case RU_JCUKEN:
                return russian(shifted);
            case RU_PHONETIC:
                return russianPhonetic(shifted);
            case UK_JCUKEN:
                return ukrainian(shifted);
            case BG_PHONETIC:
                return bulgarian(shifted);
            case BG_BDS:
                return bulgarianBds(shifted);
            case MK_STANDARD:
                return macedonian(shifted);
            case SR_CYRILLIC:
                return serbian(shifted);
            case AR_101:
                return arabic();
            case UR_PHONETIC:
                return urdu();
            case KA_QWERTY:
                return georgian();
            case HY_EASTERN:
                return armenian(shifted);
            case JA_ROMAJI:
                return qwertyWithAccents(KeyboardLayoutId.JA_ROMAJI, shifted,
                    java.util.Collections.<String, String[]>emptyMap());
            case KO_DUBEOLSIK:
                return korean(shifted);
            case PAD_ARROWS:
                return padLayout(KeyboardLayoutId.PAD_ARROWS, false, shifted);
            case PAD_KEYPAD:
                return padLayout(KeyboardLayoutId.PAD_KEYPAD, true, shifted);
            case ETC_IPA:
                return ipa(shifted);
            default:
                return specialKeys(NumpadMode.NUMBERS);
        }
    }

    /**
     * The keypad and the cursor cluster as layouts in their own right, on 나랏글's frame.
     *
     * <p>They exist as overlays already — a toggle in a Hangul pad's left column swaps the twelve
     * cells and swaps back — which is right for a glance at the arrows mid-word and wrong for
     * sitting in a number pad for a while: an overlay is reachable only from a Hangul pad, and it
     * is a mode on top of a layout rather than a layout. These are stops on the globe key, off
     * unless the user turns them on.
     */
    /**
     * The Keypad and Arrows pages. The cell beside Meta is Shift, the way it is on the left of a
     * letter page: a tap is one Shift for the next key — Shift+arrow selects — and a hold keeps it
     * down until it is pressed again.
     */
    private static KeyboardLayout padLayout(KeyboardLayoutId id, boolean digits, boolean shifted) {
        List<List<SoftwareKeySpec>> rows = new ArrayList<>(4);
        rows.add(phoneRow(0, phoneGap("pad0", 1),
            padLayoutCell(digits, 0), padLayoutCell(digits, 1), padLayoutCell(digits, 2),
            backspaceKey().withColumnSpan(2)));
        rows.add(phoneRow(1, phoneGap("pad1", 1),
            padLayoutCell(digits, 3), padLayoutCell(digits, 4), padLayoutCell(digits, 5),
            phoneSpaceKey()));
        rows.add(phoneRow(2, shiftKey(shifted),
            padLayoutCell(digits, 6), padLayoutCell(digits, 7), padLayoutCell(digits, 8),
            letterPeriodKey(),
            enterKey()));
        List<SoftwareKeySpec> bottom = phoneRow(3, phoneGap("pad3", 1),
            padLayoutCell(digits, 9), padLayoutCell(digits, 10), padLayoutCell(digits, 11));
        bottom.addAll(phoneBottomPageKeys());
        rows.add(bottom);
        return KeyboardLayout.of(id, shifted, COLUMNS, rows);
    }

    /**
     * One cell of those two layouts. The keypad's digits type with a tap and hold the same
     * calculator character the Hangul pads hold in that place, so a hold means the same thing
     * wherever the user is; the cursor cluster is the one the overlay already draws, so the two
     * can never disagree about where ← is.
     */
    private static SoftwareKeySpec padLayoutCell(boolean digits, int cell) {
        return digits ? keypadCell(cell) : overlayPadCell(PhoneOverlay.NAV, cell);
    }

    /**
     * One keypad cell: the digit on a tap and the calculator character on a hold.
     *
     * <p>There is one of these rather than two. The 123 overlay and the Keypad layout are the same
     * pad reached two ways, and a cell that held nothing under the overlay while its twin held `+`
     * was a difference with no reason behind it.
     */
    private static SoftwareKeySpec keypadCell(int cell) {
        return digit("pad.num." + cell, PadHolds.digit(cell))
            .withColumnSpan(2)
            .withLongPress(PadHolds.symbol(cell));
    }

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
    private static KeyboardLayout specialChars(boolean numberRow) {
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

    /** Built on first use and kept: the view asks for its layout on every draw and touch. */
    private static final java.util.Map<KeyboardLayoutId, KeyboardLayout[]> REMOTE_PAGES =
        new java.util.EnumMap<>(KeyboardLayoutId.class);

    /**
     * The remote-desktop page wearing {@code id}'s caps (RemoteDesktopLayouts). Every key there is
     * a key event — the US letter at its position, the period, space, backspace and Enter — so a
     * remote machine's own IME is what composes; Shift goes with the press as a real Shift. The
     * holds are the letter pages' digits and symbols, typed as text.
     */
    public static KeyboardLayout remoteDesktop(KeyboardLayoutId id, boolean shifted) {
        // computeIfAbsent is API 24; the legacy build runs on 14.
        synchronized (REMOTE_PAGES) {
            KeyboardLayout[] pair = REMOTE_PAGES.get(id);
            if (pair == null) {
                pair = new KeyboardLayout[] {
                    buildRemoteDesktop(id, false), buildRemoteDesktop(id, true)};
                REMOTE_PAGES.put(id, pair);
            }
            return pair[shifted ? 1 : 0];
        }
    }

    private static KeyboardLayout buildRemoteDesktop(KeyboardLayoutId id, boolean shifted) {
        String[] letters = RemoteDesktopLayouts.LETTER_ROWS;
        List<List<SoftwareKeySpec>> rows = new ArrayList<>(4);
        for (int row = 0; row < letters.length; row++) {
            List<SoftwareKeySpec> keys = new ArrayList<>(10);
            if (row == 2) {
                keys.add(shiftKey(shifted));
            }
            String holds = HOLDS_10_9_7[row];
            for (int i = 0; i < letters[row].length(); i++) {
                char letter = letters[row].charAt(i);
                SoftwareKeySpec key = SoftwareKeySpec.enabled(
                    "touch.rd." + letter,
                    RemoteDesktopLayouts.letterCap(id, letter, shifted),
                    SemanticInput.physicalKey(RawKey.valueOf(
                        String.valueOf(Character.toUpperCase(letter)))));
                if (i < holds.length()) {
                    key = key.withLongPress(String.valueOf(holds.charAt(i)));
                }
                keys.add(key);
            }
            if (row == 1) {
                keys.add(SoftwareKeySpec.enabled(
                    "touch.rd.backspace", "⌫", SemanticInput.physicalKey(RawKey.BACKSPACE)));
            }
            if (row == 2) {
                keys.add(SoftwareKeySpec.enabled("touch.rd.period",
                    RemoteDesktopLayouts.periodCap(id, shifted),
                    SemanticInput.physicalKey(RawKey.PERIOD)));
                keys.add(SoftwareKeySpec.enabled(
                    "touch.rd.enter", "⏎", SemanticInput.physicalKey(RawKey.ENTER)));
            }
            rows.add(keys);
        }
        // A Korean far side reads the right Ctrl as 한자 and the right Alt as 한/영 (owner,
        // 2026-11-18), so the 2-beolsik page puts them either side of space where a Korean
        // keyboard has them, in Tab's and Esc's cells; both are a tap away on the !# page.
        boolean korean = id == KeyboardLayoutId.KO_DUBEOLSIK;
        rows.add(KeyboardLayout.row(
            SoftwareKeySpec.control("touch.modifier.ctrl", "Ctrl", ControlKey.CTRL),
            SoftwareKeySpec.control("touch.modifier.meta", "Meta", ControlKey.META),
            SoftwareKeySpec.control("touch.modifier.alt", "Alt", ControlKey.ALT),
            korean
                ? SoftwareKeySpec.enabled(
                    "touch.rd.hanja", "漢", SemanticInput.physicalKey(RawKey.CTRL_RIGHT))
                : SoftwareKeySpec.enabled(
                    "touch.rd.tab", "Tab", SemanticInput.physicalKey(RawKey.TAB)),
            SoftwareKeySpec
                .enabled("touch.rd.space", "space", SemanticInput.physicalKey(RawKey.SPACE))
                .withColumnSpan(SPACE_COLUMN_SPAN),
            korean
                ? SoftwareKeySpec.enabled(
                    "touch.rd.hanyeong", "한/영", SemanticInput.physicalKey(RawKey.ALT_RIGHT))
                : SoftwareKeySpec.enabled(
                    "touch.rd.escape", "Esc", SemanticInput.physicalKey(RawKey.ESCAPE)),
            specialCharsKey(),
            // The globe walks the remote layouts chosen for this screen and stays in the mode,
            // which runs until the menu's RDsk turns it off (owner, 2026-11-18); its hold is the
            // menu, as everywhere.
            layoutToggleKey()
        ));
        return KeyboardLayout.of(id, shifted, COLUMNS, rows);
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

    public static KeyboardLayoutId otherLetters(KeyboardLayoutId id) {
        return id == KeyboardLayoutId.EN_QWERTY
            ? KeyboardLayoutId.KO_DUBEOLSIK
            : KeyboardLayoutId.EN_QWERTY;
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
     * Tab. A tap types one, chording with whatever modifier is armed; a hold latches it down and
     * leaves it there until the next hold lets it up, which is the only way to hold a key on a
     * keyboard with no key to hold.
     */
    private static SoftwareKeySpec tabKey() {
        return SoftwareKeySpec
            .enabled("touch.edit.tab", "Tab", SemanticInput.rawKey(RawKey.TAB))
            .withLongPressControl(ControlKey.TAB_HOLD);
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
    private static SoftwareKeySpec phoneGap(String id, int span) {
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
    private static SoftwareKeySpec overlayPadCell(PhoneOverlay overlay, int cell) {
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

    /** A pad cell: the Hangul key, unless an overlay has taken the pad over. */
    private static SoftwareKeySpec padCell(
            PhoneOverlay overlay, int cell, SoftwareKeySpec letters) {
        return overlay == PhoneOverlay.NONE ? letters : overlayPadCell(overlay, cell);
    }

    /**
     * The globe: a tap moves to the next layout, a hold opens the menu page. The menu had a key
     * of its own and no longer needs one — it is opened rarely and from anywhere, which is what a
     * hold is for. The corner "m" says where the hold goes, since a control has no character of
     * its own to show there. Holding it used to reach 한자; that key still sits on the pad page.
     */
    private static SoftwareKeySpec layoutToggleKey() {
        return SoftwareKeySpec
            .control("touch.layout.toggle", "\uD83C\uDF10", ControlKey.LAYOUT_TOGGLE)
            .withLongPressControl(ControlKey.MENU_LAYER)
            .withLongPressHint("m");
    }

    /** !#: a tap opens the symbols page, a hold opens the pad — marked "p" in the corner. */
    private static SoftwareKeySpec specialCharsKey() {
        return SoftwareKeySpec
            .control("touch.layer.chars", "!#", ControlKey.SPECIAL_CHARS_LAYER)
            .withLongPressControl(ControlKey.SPECIAL_KEYS_LAYER)
            .withLongPressHint("p");
    }

    /**
     * Converts the reading before the cursor to Hanja. Labelled 漢 — the character for itself,
     * which is the shortest way to say what the key does and needs no translating.
     */
    private static SoftwareKeySpec hanjaKey() {
        return SoftwareKeySpec.control("touch.key.hanja.letters", "漢", ControlKey.HANJA);
    }

    /** A cell left empty because the key that was in it moved onto another key's hold. */
    private static SoftwareKeySpec vacatedCell(String id) {
        return SoftwareKeySpec.disabled("touch.gap." + id, " ");
    }

    /** The two page keys that close a 12-key page's bottom row, one column each. */
    private static List<SoftwareKeySpec> phoneBottomPageKeys() {
        return Arrays.asList(
            specialCharsKey(),
            layoutToggleKey()
        );
    }

    /**
     * Ends the syllable being composed and starts the next one, without typing anything. It sits
     * on 천지인's bottom row, to the left of ㅇㅁ, where the full stop used to be: that punctuation
     * is on the key beside Enter, and the cell Next had is Shift's now.
     */
    private static SoftwareKeySpec commitKey() {
        return SoftwareKeySpec
            .enabled("touch.phone.commit", "Next", SemanticInput.flush());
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

    private static SoftwareKeySpec phoneSpaceKey() {
        return SoftwareKeySpec
            .enabled("touch.text.space", "space", SemanticInput.text(" "))
            .withColumnSpan(2);
    }

    /** Puts one 12-key row together: the modifier, the row's own cells, and nothing else. */
    private static List<SoftwareKeySpec> phoneRow(int row, SoftwareKeySpec... cells) {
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

    /**
     * A five-row page for pictures and tests: delegates to {@link #prependNumberRow} over
     * unshifted QWERTY so the demo and test geometry match the shipping per-orientation numbers row
     * option (keyboard height unchanged, each row one fifth of it; five-row letter layouts become
     * six rows when that option is enabled).
     */
    static KeyboardLayout fiveRowDemo() {
        return prependNumberRow(of(KeyboardLayoutId.EN_QWERTY, false));
    }

    // ---- Letter pages ----

    private static KeyboardLayout english(boolean shifted) {
        List<List<SoftwareKeySpec>> rows = new ArrayList<>(3);
        rows.add(KeyboardLayout.row(
            letter("q", shifted), letter("w", shifted), letter("e", shifted),
            letter("r", shifted), letter("t", shifted), letter("y", shifted),
            letter("u", shifted), letter("i", shifted), letter("o", shifted),
            letter("p", shifted)
        ));
        rows.add(KeyboardLayout.row(
            letter("a", shifted), letter("s", shifted), letter("d", shifted),
            letter("f", shifted), letter("g", shifted), letter("h", shifted),
            letter("j", shifted), letter("k", shifted), letter("l", shifted),
            backspaceKey()
        ));
        rows.add(KeyboardLayout.row(
            shiftKey(shifted),
            letter("z", shifted), letter("x", shifted), letter("c", shifted),
            letter("v", shifted), letter("b", shifted), letter("n", shifted),
            letter("m", shifted),
            letterPeriodKey(), enterKey()
        ));
        return letterPage(KeyboardLayoutId.EN_QWERTY, shifted, rows, HOLDS_10_9_7);
    }

    /**
     * Dvorak in its own 7/10/9 shape. The three cells the top row does not need for letters carry
     * Enter, backspace and the period, on the left where they are out of the way of the letters.
     */
    private static KeyboardLayout dvorak(boolean shifted) {
        List<List<SoftwareKeySpec>> rows = new ArrayList<>(3);
        rows.add(KeyboardLayout.row(
            enterKey(), backspaceKey(), letterPeriodKey(),
            letter("p", shifted), letter("y", shifted), letter("f", shifted),
            letter("g", shifted), letter("c", shifted), letter("r", shifted),
            letter("l", shifted)
        ));
        rows.add(KeyboardLayout.row(
            letter("a", shifted), letter("o", shifted), letter("e", shifted),
            letter("u", shifted), letter("i", shifted), letter("d", shifted),
            letter("h", shifted), letter("t", shifted), letter("n", shifted),
            letter("s", shifted)
        ));
        rows.add(KeyboardLayout.row(
            shiftKey(shifted),
            letter("q", shifted), letter("j", shifted), letter("k", shifted),
            letter("x", shifted), letter("b", shifted), letter("m", shifted),
            letter("w", shifted), letter("v", shifted), letter("z", shifted)
        ));
        return letterPage(KeyboardLayoutId.EN_DVORAK, shifted, rows, HOLDS_7_10_9);
    }

    /**
     * Colemak, on QWERTY's grid with every letter in Colemak's own place: nine across the top, ten
     * on the home row (the {@code o} takes the cell QWERTY gives to the semicolon), seven below.
     * That leaves one cell at the top right — where Colemak's semicolon sits — and backspace goes
     * there, since the home row is full. The hold groups follow the rows: symbols up top, digits
     * on the home row, marks below, none of them split or padded.
     */
    private static KeyboardLayout colemak(boolean shifted) {
        List<List<SoftwareKeySpec>> rows = new ArrayList<>(3);
        rows.add(KeyboardLayout.row(
            letter("q", shifted), letter("w", shifted), letter("f", shifted),
            letter("p", shifted), letter("g", shifted), letter("j", shifted),
            letter("l", shifted), letter("u", shifted), letter("y", shifted),
            backspaceKey()
        ));
        rows.add(KeyboardLayout.row(
            letter("a", shifted), letter("r", shifted), letter("s", shifted),
            letter("t", shifted), letter("d", shifted), letter("h", shifted),
            letter("n", shifted), letter("e", shifted), letter("i", shifted),
            letter("o", shifted)
        ));
        rows.add(KeyboardLayout.row(
            shiftKey(shifted),
            letter("z", shifted), letter("x", shifted), letter("c", shifted),
            letter("v", shifted), letter("b", shifted), letter("k", shifted),
            letter("m", shifted),
            letterPeriodKey(), enterKey()
        ));
        return letterPage(KeyboardLayoutId.EN_COLEMAK, shifted, rows, HOLDS_9_10_7);
    }

    // ---- Latin pages beyond English (RFC-0011 §2.14) ----

    /**
     * QWERTY's own shape with a language's accented letters held under their base letters. The
     * group hold — the digit, symbol or mark the key has always carried — stays the first candidate,
     * so holding without moving types what it always did; the accents follow, reached by sliding
     * along the strip the hold raises.
     */
    private static KeyboardLayout qwertyWithAccents(
            KeyboardLayoutId id, boolean shifted, java.util.Map<String, String[]> accents) {
        return latinQwertyShape(id, shifted, "qwertyuiop", "asdfghjkl", "zxcvbnm", accents,
            java.util.Locale.ROOT);
    }

    /**
     * QWERTY's 10/9/7 shape with the letters given row by row — QWERTZ hands in its own top and
     * bottom rows — the accents held, and capitals made in {@code locale} (Turkish: i → İ, ı → I).
     */
    private static KeyboardLayout latinQwertyShape(
            KeyboardLayoutId id, boolean shifted, String top, String home, String bottom,
            java.util.Map<String, String[]> accents, java.util.Locale locale) {
        return latinQwertyShape(id, shifted, top, home, bottom, null, accents, locale);
    }

    /**
     * The same, with a fourth letter row — a language whose own letters are too frequent to live
     * on flicks gets them as real keys, and the five-row geometry shortens every row to a fifth
     * of the same height (the owner's split, 2026-08-26). The flicks stay, so both paths work.
     */
    private static KeyboardLayout latinQwertyShape(
            KeyboardLayoutId id, boolean shifted, String top, String home, String bottom,
            String extraRow, java.util.Map<String, String[]> accents, java.util.Locale locale) {
        if (top.length() != 10 || home.length() != 9 || bottom.length() != 7) {
            throw new IllegalArgumentException("QWERTY shape is 10/9/7 letters");
        }
        List<List<SoftwareKeySpec>> rows = new ArrayList<>(3);
        List<SoftwareKeySpec> first = new ArrayList<>(10);
        for (char c : top.toCharArray()) {
            first.add(letter(String.valueOf(c), shifted, locale));
        }
        rows.add(KeyboardLayout.row(first.toArray(new SoftwareKeySpec[0])));
        List<SoftwareKeySpec> second = new ArrayList<>(10);
        for (char c : home.toCharArray()) {
            second.add(letter(String.valueOf(c), shifted, locale));
        }
        second.add(backspaceKey());
        rows.add(KeyboardLayout.row(second.toArray(new SoftwareKeySpec[0])));
        List<SoftwareKeySpec> third = new ArrayList<>(10);
        third.add(shiftKey(shifted));
        for (char c : bottom.toCharArray()) {
            third.add(letter(String.valueOf(c), shifted, locale));
        }
        third.add(letterPeriodKey());
        third.add(enterKey());
        rows.add(KeyboardLayout.row(third.toArray(new SoftwareKeySpec[0])));
        if (extraRow != null) {
            List<SoftwareKeySpec> fourth = new ArrayList<>(10);
            for (char c : extraRow.toCharArray()) {
                fourth.add(letter(String.valueOf(c), shifted, locale));
            }
            rows.add(KeyboardLayout.row(fourth.toArray(new SoftwareKeySpec[0])));
        }
        return letterPage(id, shifted,
            withAccents(withHolds(rows, HOLDS_10_9_7), accents, shifted, locale), null);
    }

    /**
     * Spanish, for Spain and Latin America alike: QWERTY with ñ as the tenth key of the home row —
     * the cell QWERTY gives to backspace — so backspace drops to the bottom letter row and the
     * period, which that row can no longer hold, goes to the language cell beside space with
     * {@code , ¿ ¡} under it. The owner's decision (RFC-0011 §7): Gboard's arrangement.
     */
    private static KeyboardLayout spanish(boolean shifted) {
        List<List<SoftwareKeySpec>> rows = new ArrayList<>(3);
        rows.add(KeyboardLayout.row(
            letter("q", shifted), letter("w", shifted), letter("e", shifted),
            letter("r", shifted), letter("t", shifted), letter("y", shifted),
            letter("u", shifted), letter("i", shifted), letter("o", shifted),
            letter("p", shifted)
        ));
        rows.add(KeyboardLayout.row(
            letter("a", shifted), letter("s", shifted), letter("d", shifted),
            letter("f", shifted), letter("g", shifted), letter("h", shifted),
            letter("j", shifted), letter("k", shifted), letter("l", shifted),
            letter("ñ", shifted)
        ));
        rows.add(KeyboardLayout.row(
            shiftKey(shifted),
            letter("z", shifted), letter("x", shifted), letter("c", shifted),
            letter("v", shifted), letter("b", shifted), letter("n", shifted),
            letter("m", shifted),
            backspaceKey(), enterKey()
        ));
        return letterPage(KeyboardLayoutId.ES_QWERTY, shifted,
            withAccents(withHolds(rows, HOLDS_10_9_7), LatinAccents.SPANISH, shifted,
                java.util.Locale.ROOT), null);
    }

    /** German QWERTZ in ten columns: y and z swapped, ü ö ä under u o a, ß under s. */
    private static KeyboardLayout german(boolean shifted) {
        // The umlauts and ß are alphabet members: a fourth letter row seats them (with the German
        // quotes and the euro), rather than an eleventh column narrowing every key.
        return latinQwertyShape(KeyboardLayoutId.DE_QWERTZ, shifted,
            "qwertzuiop", "asdfghjkl", "yxcvbnm", "üöäß„“€-?!",
            LatinAccents.GERMAN, java.util.Locale.GERMAN);
    }

    /**
     * Turkish Q in ten columns. Turkish has both i and ı; the key is i (the commoner, and the one
     * every other layout has there) and ı is held under it — the owner's decision (RFC-0011 §7).
     * Capitals follow Turkish: i → İ and ı → I.
     */
    private static KeyboardLayout turkish(boolean shifted) {
        // ı is one of Turkish's commonest letters — it and its five siblings get a real row.
        return latinQwertyShape(KeyboardLayoutId.TR_QWERTY, shifted,
            "qwertyuiop", "asdfghjkl", "zxcvbnm", "üıöşğç“”₺?",
            LatinAccents.TURKISH, new java.util.Locale("tr"));
    }

    /**
     * French AZERTY as phones draw it: 10/10/6. The home row is ten letters (m where QWERTY has the
     * semicolon), so backspace drops to the bottom letter row, which has only six letters and so
     * holds {@code ⇧ w x c v b n ⌫ . ⏎} exactly (RFC-0011 §2.12). The fifteen accented letters are
     * held under their vowels and c — the hold strip is what makes that workable.
     */
    private static KeyboardLayout french(boolean shifted) {
        List<List<SoftwareKeySpec>> rows = new ArrayList<>(3);
        rows.add(KeyboardLayout.row(
            letter("a", shifted), letter("z", shifted), letter("e", shifted),
            letter("r", shifted), letter("t", shifted), letter("y", shifted),
            letter("u", shifted), letter("i", shifted), letter("o", shifted),
            letter("p", shifted)
        ));
        rows.add(KeyboardLayout.row(
            letter("q", shifted), letter("s", shifted), letter("d", shifted),
            letter("f", shifted), letter("g", shifted), letter("h", shifted),
            letter("j", shifted), letter("k", shifted), letter("l", shifted),
            letter("m", shifted)
        ));
        rows.add(KeyboardLayout.row(
            shiftKey(shifted),
            letter("w", shifted), letter("x", shifted), letter("c", shifted),
            letter("v", shifted), letter("b", shifted), letter("n", shifted),
            backspaceKey(), frenchPeriodKey(), enterKey()
        ));
        List<SoftwareKeySpec> fourth = new ArrayList<>(10);
        for (char c : "éèêàçùâûîô".toCharArray()) {
            fourth.add(letter(String.valueOf(c), shifted, java.util.Locale.FRENCH));
        }
        rows.add(KeyboardLayout.row(fourth.toArray(new SoftwareKeySpec[0])));
        return letterPage(KeyboardLayoutId.FR_AZERTY, shifted,
            withAccents(withHolds(rows, HOLDS_10_10_6), LatinAccents.FRENCH, shifted,
                java.util.Locale.FRENCH), null);
    }

    /**
     * Greek, each letter on the key its PC layout uses: the top row is {@code ; ς ε ρ τ υ θ ι ο π}
     * — the {@code ;} is the Greek question mark, on the very key that carries the tonos dead key
     * on a PC, and here it holds the ano teleia {@code ·}, Greek's semicolon. The tone vowels are
     * held under their plain vowels, the way the Latin pages hold their accents; capitals keep the
     * tonos (Ά), which is how dictionaries write them.
     */
    private static KeyboardLayout greek(boolean shifted) {
        List<List<SoftwareKeySpec>> rows = new ArrayList<>(3);
        List<SoftwareKeySpec> first = new ArrayList<>(10);
        // The question-mark key keeps its column's digit as its first hold, like every other key
        // in the row, with the ano teleia after it; the letters then take 2 through 0.
        first.add(SoftwareKeySpec
            .enabled("touch.text.erotimatiko", ";", SemanticInput.text(";"))
            .withLongPress("1")
            .withFlicks(null, "·", null, null));
        for (char c : "ςερτυθιοπ".toCharArray()) {
            first.add(letter(String.valueOf(c), shifted));
        }
        rows.add(KeyboardLayout.row(first.toArray(new SoftwareKeySpec[0])));
        List<SoftwareKeySpec> second = new ArrayList<>(10);
        for (char c : "ασδφγηξκλ".toCharArray()) {
            second.add(letter(String.valueOf(c), shifted));
        }
        second.add(backspaceKey());
        rows.add(KeyboardLayout.row(second.toArray(new SoftwareKeySpec[0])));
        List<SoftwareKeySpec> third = new ArrayList<>(10);
        third.add(shiftKey(shifted));
        for (char c : "ζχψωβνμ".toCharArray()) {
            third.add(letter(String.valueOf(c), shifted));
        }
        third.add(letterPeriodKey());
        third.add(enterKey());
        rows.add(KeyboardLayout.row(third.toArray(new SoftwareKeySpec[0])));
        List<SoftwareKeySpec> fourth = new ArrayList<>(10);
        for (char c : "άέήίόύώϊϋ€".toCharArray()) {
            fourth.add(letter(String.valueOf(c), shifted));
        }
        rows.add(KeyboardLayout.row(fourth.toArray(new SoftwareKeySpec[0])));
        return letterPage(KeyboardLayoutId.EL_QWERTY, shifted,
            withAccents(withHolds(rows, new String[] {"234567890", HOLD_SYMBOLS, HOLD_MARKS}),
                LatinAccents.GREEK, shifted, java.util.Locale.ROOT), null);
    }

    /**
     * The IPA page, for phonetic transcription (issue #11). The symbols have no case, so Shift
     * turns the page over instead: the first page carries what an English or general transcription
     * needs — the vowels of the lexical sets, the fricatives and affricates English spells with two
     * letters, the taps and the glottal stop — and the second the rest of the pulmonic consonants,
     * the rounded and back vowels, and the diacritics that hang on the symbol before them.
     *
     * <p>Each key holds one more symbol of its own family, so the pair that is easy to confuse —
     * ʃ and ɕ, x and χ, ɹ and ɻ — sits under the same finger rather than on another page.
     */
    /**
     * The phonetic page. The symbols sit at the letters they sound like ({@link IpaKeys}) and
     * Shift turns to the plain letters, because a transcription needs both and switching layouts
     * every other character is not typing.
     */
    private static KeyboardLayout ipa(boolean letters) {
        String[][] cells = letters ? IpaKeys.LETTERS : IpaKeys.SYMBOLS;
        List<List<SoftwareKeySpec>> rows = new ArrayList<>(3);
        rows.add(ipaRow(cells[0], null, null));
        rows.add(ipaRow(cells[1], null, backspaceKey()));
        rows.add(ipaRow(cells[2], shiftKey(letters), enterKey()));
        return letterPage(KeyboardLayoutId.ETC_IPA, letters, rows, null);
    }

    private static UserLayout cachedUserSource;
    private static int cachedUserRevision = -1;
    private static KeyboardLayout cachedUserBase;
    private static KeyboardLayout cachedUserShifted;
    private static KeyboardLayout cachedUserBaseNumberRow;
    private static KeyboardLayout cachedUserShiftedNumberRow;

    private static synchronized KeyboardLayout userPage(boolean shifted, boolean numberRow) {
        UserLayout installed = UserLayouts.current();
        // Nothing installed: the globe has to have somewhere to go, so the page falls back
        // to QWERTY rather than to an empty grid.
        if (installed == null) {
            return of(KeyboardLayoutId.EN_QWERTY, shifted, numberRow);
        }
        int rev = UserLayouts.revision();
        if (cachedUserSource != installed || cachedUserRevision != rev) {
            cachedUserBase = user(installed, false);
            cachedUserShifted = user(installed, true);
            cachedUserBaseNumberRow = prependNumberRow(cachedUserBase);
            cachedUserShiftedNumberRow = prependNumberRow(cachedUserShifted);
            cachedUserSource = installed;
            cachedUserRevision = rev;
        }
        if (numberRow) {
            return shifted ? cachedUserShiftedNumberRow : cachedUserBaseNumberRow;
        }
        return shifted ? cachedUserShifted : cachedUserBase;
    }

    /**
     * The layout somebody installed themselves (issue #11). The file says which letters are on the
     * three rows and what each one holds; everything around them is the keyboard's, so the page has
     * the same backspace, Shift, Enter and bottom row as every other. Shift types the capitals the
     * platform knows, which is what a letter layout means.
     */
    static KeyboardLayout user(UserLayout layout, boolean shifted) {
        List<List<SoftwareKeySpec>> rows = new ArrayList<>(3);
        for (int index = 0; index < layout.rows().size(); index++) {
            List<SoftwareKeySpec> row = new ArrayList<>(COLUMNS);
            // The keys the file names, then the keyboard's own around them. The grid is ten
            // columns wide whatever the file says, so a short row is padded and a long one is cut:
            // the page has to be a page before it is anybody's layout.
            int reserved = index == 0 ? 0 : index == 1 ? 1 : 2;
            if (index == 2) {
                row.add(shiftKey(shifted));
            }
            List<UserLayout.Key> keys = layout.rows().get(index);
            int room = COLUMNS - reserved;
            for (int k = 0; k < keys.size() && k < room; k++) {
                UserLayout.Key key = keys.get(k);
                String types = shifted ? key.types.toUpperCase(java.util.Locale.ROOT) : key.types;
                // Named by where it sits, not by what it types: a file may put two keys that start
                // with the same character on the same page (ch and c), and two keys with one name
                // are one key to everything that looks a key up.
                SoftwareKeySpec spec = SoftwareKeySpec.enabled(
                    "touch.user." + index + "." + k, types, SemanticInput.text(types));
                row.add(key.holds.isEmpty()
                    ? spec : spec.withLongPress(key.holds.toArray(new String[0])));
            }
            for (int pad = Math.min(keys.size(), room); pad < room; pad++) {
                row.add(vacatedCell("user." + index + "." + pad));
            }
            if (index == 1) {
                row.add(backspaceKey());
            } else if (index == 2) {
                row.add(enterKey());
            }
            rows.add(KeyboardLayout.row(row.toArray(new SoftwareKeySpec[0])));
        }
        return letterPage(KeyboardLayoutId.ETC_USER, shifted, rows, null);
    }

    /** One IPA row: "typed held held…" cells, with the row's own first and last keys around them. */
    private static List<SoftwareKeySpec> ipaRow(String[] cells, SoftwareKeySpec first,
                                                SoftwareKeySpec last) {
        List<SoftwareKeySpec> row = new ArrayList<>(10);
        if (first != null) {
            row.add(first);
        }
        for (String cell : cells) {
            String typed = IpaKeys.typed(cell);
            SoftwareKeySpec key = SoftwareKeySpec.enabled(
                "touch.ipa." + Integer.toHexString(typed.codePointAt(0)),
                typed, SemanticInput.text(typed));
            String[] held = IpaKeys.held(cell);
            row.add(held.length == 0 ? key : key.withLongPress(held));
        }
        if (last != null) {
            row.add(last);
        }
        return KeyboardLayout.row(row.toArray(new SoftwareKeySpec[0]));
    }

    /**
     * Hebrew, each letter where the standard layout puts it, written here in visual left-to-right
     * order (the top row reads ק ר א ט ו ן ם פ from the right, which is how Hebrew reads it).
     * Hebrew has no capitals, so there is no Shift and no shifted page; the cell Shift would take
     * goes back to the letters, and the freed top-row corner widens backspace to two columns. The
     * period sits in the language cell with the comma, geresh, gershayim and maqaf under it.
     */
    private static KeyboardLayout hebrew() {
        List<List<SoftwareKeySpec>> rows = new ArrayList<>(3);
        List<SoftwareKeySpec> first = new ArrayList<>(9);
        for (char c : "פםןוטארק".toCharArray()) {
            first.add(letter(String.valueOf(c), false));
        }
        first.add(backspaceKey().withColumnSpan(2));
        rows.add(KeyboardLayout.row(first.toArray(new SoftwareKeySpec[0])));
        List<SoftwareKeySpec> second = new ArrayList<>(10);
        for (char c : "ףךלחיעכגדש".toCharArray()) {
            second.add(letter(String.valueOf(c), false));
        }
        rows.add(KeyboardLayout.row(second.toArray(new SoftwareKeySpec[0])));
        List<SoftwareKeySpec> third = new ArrayList<>(10);
        for (char c : "ץתצמנהבסז".toCharArray()) {
            third.add(letter(String.valueOf(c), false));
        }
        third.add(enterKey());
        rows.add(KeyboardLayout.row(third.toArray(new SoftwareKeySpec[0])));
        return letterPage(KeyboardLayoutId.HE_STANDARD, false,
            withHolds(rows, HOLDS_9_10_7), null);
    }

    /**
     * Persian, on ISIRI 9147's positions squeezed into ten columns (RFC-0011 §2.6.1, the owner's
     * 10-column decision): the four dotted twins ث ذ ظ ژ ride upward flicks on ت د ط ز — the dots
     * sit on top, so the mark's-own-way rule already says up — which leaves 28 base letters. The
     * rows keep ISIRI's order, written here in visual left-to-right; چ and گ, the last letters of
     * ISIRI's crowded first and second rows, close the third. No capitals, so no Shift and one
     * page, like Hebrew. The hamza family rides flicks on ا و ی ه; the digits held under the keys
     * are Persian's own ۰–۹, which is what ISIRI puts on its primary layer; and the space bar
     * flicks up to the ZWNJ — Persian's half-space, ISIRI's Shift+Space — which everyday spelling
     * cannot do without.
     */
    private static KeyboardLayout persian() {
        // ★ 두 번째 판 (issue #4, @xmha97 제안 그대로, 2026-08-29). 첫 판은 좌우가 뒤집혀
        // 있었다 — 읽기 시작점을 화면 오른쪽에 두었지만, 페르시아 키보드(하드웨어도 Gboard 도)는
        // 물리 배열과 같은 시각 순서, 곧 ض 쪽이 왼쪽이다. 이 판은 보고자가 그려 준 배열이다:
        // QWERTY 처럼 글자 세 줄, 표준 글자들이 제 위치에, ⌫/⏎ 는 줄 오른쪽 끝에, 그리고
        // 저빈도 글자·타슈킬·페르시아 문장부호는 각 키의 보조 글자로 — 길게 눌러도, 위로 짧게
        // 끌어도 나온다.
        String[][] letters = {
            {"ص", "ث", "ق", "ف", "غ", "ع", "ه", "خ", "ج", "ح"},
            {"س", "ی", "ب", "ل", "ا", "ت", "ن", "م", "ک"},
            {"ظ", "ط", "ز", "ر", "ذ", "د", "پ", "و"},
        };
        String[][] seconds = {
            {"۱", "۲", "۳", "۴", "۵", "۶", "۷", "۸", "۹", "۰"},
            {"ش", "ئ", "\u0651", "\u0640", "آ", "\u064F", "\u0650", "\u064E", "گ"},
            {"ض", "ة", "ژ", "،", "؛", "»", "«", "؟"},
        };
        List<List<SoftwareKeySpec>> rows = new ArrayList<>(4);
        for (int r = 0; r < letters.length; r++) {
            List<SoftwareKeySpec> row = new ArrayList<>(10);
            for (int c = 0; c < letters[r].length; c++) {
                row.add(letter(letters[r][c], false)
                    .withLongPress(seconds[r][c])
                    .withFlicks(null, seconds[r][c], null, null));
            }
            if (r == 1) {
                row.add(backspaceKey());
            }
            if (r == 2) {
                // The period carries چ, the letter the ten columns squeezed out of the top row.
                row.add(letterPeriodKey()
                    .withLongPress("چ")
                    .withFlicks(null, "چ", null, null));
                row.add(enterKey());
            }
            rows.add(KeyboardLayout.row(row.toArray(new SoftwareKeySpec[0])));
        }
        List<SoftwareKeySpec> bottom =
            new ArrayList<>(bottomRow(bottomRowCellFor(KeyboardLayoutId.FA_ISIRI)));
        for (int i = 0; i < bottom.size(); i++) {
            if ("touch.text.space".equals(bottom.get(i).stableKeyId())) {
                bottom.set(i, bottom.get(i).withFlicks(null, "\u200c", null, null));
            }
        }
        List<List<SoftwareKeySpec>> all = new ArrayList<>(rows);
        all.add(bottom);
        return KeyboardLayout.of(KeyboardLayoutId.FA_ISIRI, false, COLUMNS, all);
    }

    /**
     * Thai on Kedmanee's (TIS 820) positions — the first four-letter-row page, five rows in all,
     * each one fifth of the same keyboard height. Kedmanee's base layer keeps its rows and order;
     * its <em>Shift layer rides the upward flicks</em>, key for key, so a Kedmanee typist's "shift
     * reaches the rare twin" habit becomes "flick up". The letters squeezed out of the ten columns
     * ride their kin: the obsolete ฃ ฅ under ข ค, the twenty-word ใ under ไ, ง down from its
     * fellow velar ก, and ฟ carries its whole family — ฤ up, ฝ down, ๅ left, ฦ right. The held
     * digits are Thai's own ๑–๙ ๐, and the cell beside space is ๆ with ฯ held and ฿ a flick away.
     * No case, so no Shift and one page.
     */
    private static KeyboardLayout thai() {
        List<List<SoftwareKeySpec>> rows = new ArrayList<>(4);
        String[] letterRows = {"บภถุึคตจขช", "ไำพะัีรนยล", "ฟหกดเ้่าสว"};
        for (String rowLetters : letterRows) {
            List<SoftwareKeySpec> row = new ArrayList<>(10);
            for (char c : rowLetters.toCharArray()) {
                row.add(letter(String.valueOf(c), false));
            }
            rows.add(KeyboardLayout.row(row.toArray(new SoftwareKeySpec[0])));
        }
        List<SoftwareKeySpec> fourth = new ArrayList<>(10);
        for (char c : "ผปแอิืทม".toCharArray()) {
            fourth.add(letter(String.valueOf(c), false));
        }
        fourth.add(backspaceKey());
        fourth.add(enterKey());
        rows.add(KeyboardLayout.row(fourth.toArray(new SoftwareKeySpec[0])));
        List<List<SoftwareKeySpec>> held = withAccents(
            withHolds(rows, new String[] {"๑๒๓๔๕๖๗๘๙๐"}),
            LatinAccents.THAI, false, java.util.Locale.ROOT);
        List<SoftwareKeySpec> bottom = bottomRow(bottomRowCellFor(KeyboardLayoutId.TH_KEDMANEE));
        List<List<SoftwareKeySpec>> all = new ArrayList<>(held);
        all.add(bottom);
        return KeyboardLayout.of(KeyboardLayoutId.TH_KEDMANEE, false, COLUMNS, all);
    }

    /**
     * Hindi on InScript's positions, four letter rows and a signs row. InScript's genius is that
     * its Shift layer is systematic — a matra's Shift is its independent vowel, a plain
     * consonant's Shift is its aspirate — and that system rides the upward flicks here, key for
     * key (ा↑आ, क↑ख …). The signs row gathers what InScript keeps at the grid's edges: the rupee
     * sign, the nukta (ञ above it, as on its InScript key), the whole candra family on one key
     * (ॉ, with ऑ up, ऍ left, ॅ down), avagraha and om, the danda with its double above, and the
     * comma. The sibilants share स (श up, ष down) and the nasal signs share ं (ँ up, ः down).
     * Text commits as typed; the editor draws the conjuncts.
     */
    private static KeyboardLayout hindi() {
        List<List<SoftwareKeySpec>> rows = new ArrayList<>(4);
        String[] letterRows = {"ौैाीूबहगदज", "ोे्िुपरकतच", "टडमनवलसयंृ"};
        for (String rowLetters : letterRows) {
            List<SoftwareKeySpec> row = new ArrayList<>(10);
            for (char c : rowLetters.toCharArray()) {
                row.add(letter(String.valueOf(c), false));
            }
            rows.add(KeyboardLayout.row(row.toArray(new SoftwareKeySpec[0])));
        }
        List<SoftwareKeySpec> fourth = new ArrayList<>(9);
        for (char c : "₹़ॉऽॐ।,".toCharArray()) {
            fourth.add(letter(String.valueOf(c), false));
        }
        fourth.add(backspaceKey().withColumnSpan(2));
        fourth.add(enterKey());
        rows.add(KeyboardLayout.row(fourth.toArray(new SoftwareKeySpec[0])));
        List<List<SoftwareKeySpec>> held = withAccents(
            withHolds(rows, new String[] {HOLD_DIGITS}),
            LatinAccents.HINDI, false, java.util.Locale.ROOT);
        List<SoftwareKeySpec> bottom = bottomRow(bottomRowCellFor(KeyboardLayoutId.HI_INSCRIPT));
        List<List<SoftwareKeySpec>> all = new ArrayList<>(held);
        all.add(bottom);
        return KeyboardLayout.of(KeyboardLayoutId.HI_INSCRIPT, false, COLUMNS, all);
    }

    /** Russian ЙЦУКЕН: its rows, ⌫ ending the second, the squeezed-out letters on the fourth. */
    private static KeyboardLayout russian(boolean shifted) {
        return scriptPage(KeyboardLayoutId.RU_JCUKEN, shifted, new java.util.Locale("ru"),
            new String[] {"йцукенгшщз", "фывапролд\b", "\u0001ячсмить.\n", "хъжэбюё«»—"},
            LatinAccents.RUSSIAN);
    }

    /** Ukrainian: the same frame with і ї є, and ґ beside them on the fourth row. */
    private static KeyboardLayout ukrainian(boolean shifted) {
        return scriptPage(KeyboardLayoutId.UK_JCUKEN, shifted, new java.util.Locale("uk"),
            new String[] {"йцукенгшщз", "фівапролд\b", "\u0001ячсмить.\n", "хїжєбюґ«»—"},
            LatinAccents.UKRAINIAN);
    }

    /**
     * Bulgarian BDS 5237 — the country's official standard, and the arrangement its typists learn.
     * The phone keeps BDS's own order and lets the overflow fall to a fourth row: the standard is
     * 12/11/10 across a physical keyboard, and ten columns cannot hold that.
     *
     * <p>Transcribed from Microsoft's own layout table for KBDBU (learn.microsoft.com,
     * globalization/keyboards/kbdbu.html), which lists every key by codepoint. The letters here
     * and the physical table in HardwareLayoutTables are checked against each other by
     * HardwareScriptLayoutTest.
     */
    private static KeyboardLayout bulgarianBds(boolean shifted) {
        return scriptPage(KeyboardLayoutId.BG_BDS, shifted, new java.util.Locale("bg"),
            // ы is not a Bulgarian letter: BDS carries it for Russian text, on the shifted half
            // of one key, so it belongs on the physical table and not on a page of letters.
            new String[] {"уеишщксдзц", "ьяожгтнвм\b", "\u0001юйъэфхп.\n", "ачрлб«»—?!"},
            java.util.Collections.<String, String[]>emptyMap());
    }

    /**
     * Turkish F — the Turkish Standards Institution's own layout, designed in 1955 around the
     * letter frequencies of Turkish, and still the one Turkish typists are trained on. Ten columns
     * hold the first three rows' worth; q w x y ş b fall to a fourth row, as they do on the
     * Cyrillic pages.
     *
     * <p>Transcribed from Microsoft's layout table for KBDTUF
     * (learn.microsoft.com/globalization/keyboards/kbdtuf.html). Capitals follow Turkish: i → İ
     * and ı → I, which the locale-aware letter key already does.
     */
    private static KeyboardLayout turkishF(boolean shifted) {
        return scriptPage(KeyboardLayoutId.TR_F, shifted, new java.util.Locale("tr"),
            new String[] {"fgğıodrnhp", "uieaütkml\b", "\u0001jövcçzs.\n", "yşbqwx«»—,"},
            LatinAccents.TURKISH);
    }

    /**
     * Thai Pattachote — the 1960s ergonomic standard, designed to spread the work across the
     * fingers where Kedmanee had not. It sits beside Kedmanee rather than replacing it.
     *
     * <p>Base characters and their shifted partners come from Microsoft's KBDTH1 table
     * (learn.microsoft.com/globalization/keyboards/kbdth1.html), key by key. The page holds the
     * 33 base characters in rows of ten, and each shifted partner is an up-flick from the key
     * that carries its base — the same shape Kedmanee's page uses, so the two read alike.
     */
    private static KeyboardLayout thaiPattachote() {
        // Rows of ten, with backspace, shift, the period and enter taking a cell each the way the
        // Cyrillic pages do: 33 base characters do not divide into rows of letters alone.
        String[] rowSpecs = {
            "\u0E47\u0E15\u0E22\u0E2D\u0E23\u0E48\u0E14\u0E21\u0E27\u0E41",
            "\u0E49\u0E17\u0E07\u0E01\u0E31\u0E35\u0E32\u0E19\u0E40\b",
            "\u0001\u0E44\u0E02\u0E1A\u0E1B\u0E25\u0E2B\u0E34.\n",
            "\u0E04\u0E2A\u0E30\u0E08\u0E1E\u0E43\u0E0C«»—"};
        List<List<SoftwareKeySpec>> rows = new ArrayList<>(rowSpecs.length);
        for (String spec : rowSpecs) {
            List<SoftwareKeySpec> row = new ArrayList<>(10);
            for (char c : spec.toCharArray()) {
                String one = String.valueOf(c);
                switch (one) {
                    case "\u0001": row.add(shiftKey(false)); break;
                    case "\b": row.add(backspaceKey()); break;
                    case "\n": row.add(enterKey()); break;
                    case ".": row.add(letterPeriodKey()); break;
                    default: row.add(letter(one, false));
                }
            }
            rows.add(KeyboardLayout.row(row.toArray(new SoftwareKeySpec[0])));
        }
        List<List<SoftwareKeySpec>> held = withAccents(
            withHolds(rows, new String[] {
                "\u0E51\u0E52\u0E53\u0E54\u0E55\u0E56\u0E57\u0E58\u0E59\u0E50"}),
            LatinAccents.THAI_PATTACHOTE, false, java.util.Locale.ROOT);
        List<List<SoftwareKeySpec>> all = new ArrayList<>(held);
        all.add(bottomRow(bottomRowCellFor(KeyboardLayoutId.TH_PATTACHOTE)));
        return KeyboardLayout.of(KeyboardLayoutId.TH_PATTACHOTE, false, COLUMNS, all);
    }

    /**
     * Russian phonetic — the letters where their Latin sound is, after Windows' own Mnemonic
     * layout (learn.microsoft.com/globalization/keyboards/kbdrum.html). It is the second way
     * Russian is typed outside Russia, on a keyboard whose caps say QWERTY.
     *
     * <p>On glass every letter can have a key, so it does. Windows reaches ч щ э ё ю through dead
     * keys — a first key that waits for a second — which this keyboard has no composer for yet
     * (RFC-0011 G2-b); they sit on the fourth row here instead. That is also why there is no
     * physical table for this layout: a keyboard that cannot type ч is not one to offer.
     */
    private static KeyboardLayout russianPhonetic(boolean shifted) {
        return scriptPage(KeyboardLayoutId.RU_PHONETIC, shifted, new java.util.Locale("ru"),
            // 10 + 9 + 7 + 7 = the alphabet's 33 letters, none of them on a hold.
            new String[] {"яшертыуиоп", "асдфгхйкл\b", "\u0001зжцвбнм.\n", "чщэёюъь«»—"},
            java.util.Collections.<String, String[]>emptyMap());
    }

    /** Bulgarian Phonetic — the layout Bulgarian phones actually use. */
    private static KeyboardLayout bulgarian(boolean shifted) {
        return scriptPage(KeyboardLayoutId.BG_PHONETIC, shifted, new java.util.Locale("bg"),
            new String[] {"чшертъуиоп", "асдфгхйкл\b", "\u0001зжцвбнм.\n", "ящьюѝ«»—?!"},
            java.util.Collections.<String, String[]>emptyMap());
    }

    private static KeyboardLayout macedonian(boolean shifted) {
        return scriptPage(KeyboardLayoutId.MK_STANDARD, shifted, new java.util.Locale("mk"),
            new String[] {"љњертѕуиоп", "асдфгхјкл\b", "\u0001зџцвбнм.\n", "шѓжчќѝ«»—,"},
            java.util.Collections.<String, String[]>emptyMap());
    }

    private static KeyboardLayout serbian(boolean shifted) {
        return scriptPage(KeyboardLayoutId.SR_CYRILLIC, shifted, new java.util.Locale("sr"),
            new String[] {"љњертзуиоп", "асдфгхјкл\b", "\u0001ѕџцвбнм.\n", "шђжчћ«»—,!"},
            java.util.Collections.<String, String[]>emptyMap());
    }

    /**
     * Arabic on the 101 layout's positions, in visual left-to-right (it reads from ض at the top
     * right); the Shift layer's tashkil and hamza forms ride the flicks where the 101 puts them.
     */
    private static KeyboardLayout arabic() {
        return scriptPage(KeyboardLayoutId.AR_101, false, java.util.Locale.ROOT,
            new String[] {"حخهعغفقثصض", "منتالبيسش\b", "ظزوةىرؤءئ\n", "»«إأآذطكدج"},
            LatinAccents.ARABIC);
    }

    /** Urdu on the phonetic layout's positions; the Shift layer's letters ride the flicks. */
    private static KeyboardLayout urdu() {
        return scriptPage(KeyboardLayoutId.UR_PHONETIC, false, java.util.Locale.ROOT,
            new String[] {"حجبتپٹدھصط", "یکاہلنروم\b", "عغشسےفق۔،\n", "ڑڈثذژزخچگں"},
            LatinAccents.URDU);
    }

    private static KeyboardLayout georgian() {
        return scriptPage(KeyboardLayoutId.KA_QWERTY, false, java.util.Locale.ROOT,
            new String[] {"ღჯუკენგშწზ", "ფძვთაპროლ\b", "ჭჩყსმიტხ.\n", "ცდჟქბჰ„“–—"},
            java.util.Collections.<String, String[]>emptyMap());
    }

    /** Armenian (Eastern): ռ rides ր, and the everyday ligature և rides ե. */
    private static KeyboardLayout armenian(boolean shifted) {
        return scriptPage(KeyboardLayoutId.HY_EASTERN, shifted, new java.util.Locale("hy"),
            new String[] {"խւէրտեըիոպ", "ասդֆքհճկլ\b", "\u0001զցգվբնմշ\n", "չջթփղծձյօժ"},
            LatinAccents.ARMENIAN);
    }

    /** The Arabic period: the Arabic comma held, «» ؟ ؛ on the flicks. */
    private static SoftwareKeySpec arabicPeriodKey() {
        return SoftwareKeySpec
            .enabled("touch.text.period.letters", ".", SemanticInput.text("."))
            .withLongPress("،")
            .withFlicks("«", "؟", "»", "؛");
    }

    /** The Armenian full stop ։, with the western period held and the marks on the flicks. */
    private static SoftwareKeySpec armenianPeriodKey() {
        return SoftwareKeySpec
            .enabled("touch.text.period.letters", "։", SemanticInput.text("։"))
            .withLongPress(".")
            .withFlicks("՝", "՞", "՜", "՛");
    }

    /**
     * A page from marker rows — the batch builder the Cyrillic, Arabic-script and Caucasus pages
     * share (2026-08-28). Each row string is keys in visual left-to-right order: a letter makes a
     * letter key, {@code \u0001} the Shift key, {@code \b} backspace, {@code \n} enter, and
     * {@code .} the ordinary period key with its comma. Rows beyond the strings come from
     * {@code letterPage} as ever: the digit holds ride the first row, the accents table adds the
     * flicks, and the bottom row is the shared frame.
     */
    private static KeyboardLayout scriptPage(
            KeyboardLayoutId id, boolean shifted, java.util.Locale locale, String[] rowSpecs,
            java.util.Map<String, String[]> accents) {
        List<List<SoftwareKeySpec>> rows = new ArrayList<>(rowSpecs.length);
        for (String spec : rowSpecs) {
            List<SoftwareKeySpec> row = new ArrayList<>(10);
            for (int i = 0; i < spec.length(); ) {
                int cp = spec.codePointAt(i);
                i += Character.charCount(cp);
                String c = new String(Character.toChars(cp));
                switch (c) {
                    case "\u0001": row.add(shiftKey(shifted)); break;
                    case "\b": row.add(backspaceKey()); break;
                    case "\n": row.add(enterKey()); break;
                    case ".": row.add(letterPeriodKey()); break;
                    default: row.add(letter(c, shifted, locale));
                }
            }
            rows.add(KeyboardLayout.row(row.toArray(new SoftwareKeySpec[0])));
        }
        return letterPage(id, shifted,
            withAccents(withHolds(rows, new String[] {HOLD_DIGITS}), accents, shifted, locale), null);
    }

    /** The Thai repeat sign beside space: ฯ held, quotes sideways, the baht sign below. */
    private static SoftwareKeySpec thaiMaiyamokKey() {
        return SoftwareKeySpec
            .enabled("touch.text.maiyamok", "ๆ", SemanticInput.text("ๆ"))
            .withLongPress("ฯ")
            .withFlicks("\"", "ฯ", "\"", "฿");
    }


    /** The Hebrew period: the comma held, and geresh, gershayim and maqaf on the flicks. */
    private static SoftwareKeySpec hebrewPeriodKey() {
        return SoftwareKeySpec
            .enabled("touch.text.period.letters", ".", SemanticInput.text("."))
            .withLongPress(",")
            .withFlicks("׳", "״", "־", "₪");
    }

    /** The French period: the comma below the finger's ways, the guillemets left and right. */
    private static SoftwareKeySpec frenchPeriodKey() {
        return SoftwareKeySpec
            .enabled("touch.text.period", ".", SemanticInput.text("."))
            .withLongPress(",")
            .withFlicks("«", ",", "»", "€");
    }

    /** The period the Spanish page keeps beside space, with the comma and the inverted marks under it. */
    private static SoftwareKeySpec spanishPeriodKey() {
        return SoftwareKeySpec
            .enabled("touch.text.period.letters", ".", SemanticInput.text("."))
            .withLongPress(",")
            .withFlicks(",", "¿", "¡", "€");
    }

    /**
     * Puts a language's accented letters on their base keys as flicks — one direction each, the
     * mark's own direction — so the digit and symbol holds never crowd the letters the language
     * cannot do without (the owner's rule, 2026-08-24). The shifted page flicks their capitals.
     */
    private static List<List<SoftwareKeySpec>> withAccents(
            List<List<SoftwareKeySpec>> rows, java.util.Map<String, String[]> accents, boolean shifted,
            java.util.Locale locale) {
        List<List<SoftwareKeySpec>> out = new ArrayList<>(rows.size());
        for (List<SoftwareKeySpec> row : rows) {
            List<SoftwareKeySpec> updated = new ArrayList<>(row);
            for (int i = 0; i < updated.size(); i++) {
                SoftwareKeySpec key = updated.get(i);
                if (key.isControl() || !key.enabled() || key.semanticInput() == null
                        || key.semanticInput().kind() != SemanticInput.Kind.TEXT) {
                    continue;
                }
                // The base letter comes from the key's id, not its label: the shifted label is a
                // capital, and Turkish's İ does not lower-case back to i in the root locale. The
                // period key answers to "." for a layout's own punctuation and currency.
                String base;
                if (key.stableKeyId().startsWith("touch.en.")) {
                    base = key.stableKeyId().substring("touch.en.".length());
                } else if ("touch.text.period".equals(key.stableKeyId())) {
                    base = ".";
                } else {
                    continue;
                }
                String[] ways = accents.get(base);
                if (ways == null) {
                    continue;
                }
                if (ways.length > 4 && !ways[4].isEmpty()) {
                    // A fifth character replaces the group hold: the digit is the expendable one,
                    // never what the language cannot do without (Portuguese ª º).
                    key = key.withLongPress(flickWay(ways[4], shifted, locale));
                }
                updated.set(i, key.withFlicks(
                    flickWay(ways[0], shifted, locale),
                    flickWay(ways[1], shifted, locale),
                    flickWay(ways[2], shifted, locale),
                    flickWay(ways[3], shifted, locale)));
            }
            out.add(updated);
        }
        return out;
    }

    private static String flickWay(String accent, boolean shifted, java.util.Locale locale) {
        if (accent == null || accent.isEmpty()) {
            return null;
        }
        return shifted ? capital(accent, locale) : accent;
    }

    /** Adds the hold groups and the fixed bottom row to a page's three letter rows. */
    private static KeyboardLayout letterPage(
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

    /**
     * What a letter page puts in the cell beside space — the one the pad key left when the keypad
     * moved onto a hold. Each layout gets the key its own users reach for: 한자 on 2-beolsik, and
     * Esc on the Latin layouts, where it saves a trip to the keypad page every time vi is opened
     * over ssh. A layout with no obvious answer leaves it empty rather than inventing one.
     */
    private static SoftwareKeySpec bottomRowCellFor(KeyboardLayoutId id) {
        switch (id) {
            case ETC_IPA:
                // The page holds what a transcription uses most; the rest is found rather than
                // hunted for. Tap to search by name or X-SAMPA code, hold for the families.
                return SoftwareKeySpec
                    .control("touch.ipa.find", "🔎", ControlKey.IPA_FIND)
                    .withLongPressControl(ControlKey.IPA_CHART)
                    .withLongPressHint("IPA");
            case ETC_USER:
                // Somebody else's layout: this keyboard cannot know what its users reach for.
                return vacatedCell("layer");
            case KO_DUBEOLSIK:
                return hanjaKey();
            case EN_QWERTY:
            case EN_DVORAK:
            case EN_COLEMAK:
            case PT_QWERTY:
            case IT_QWERTY:
            case PL_QWERTY:
            case VI_TELEX:
            case DE_QWERTZ:
            case TR_QWERTY:
            case TR_F:
            case RU_PHONETIC:
            case BG_BDS:
            case FR_AZERTY:
            case EL_QWERTY:
            case JA_ROMAJI:
            case RU_JCUKEN:
            case UK_JCUKEN:
            case BG_PHONETIC:
            case MK_STANDARD:
            case SR_CYRILLIC:
            case UR_PHONETIC:
            case KA_QWERTY:
            case FA_ISIRI:
                // The reporter's bottom row is QWERTY's own (issue #4): the period moved up
                // beside the letters and Esc keeps its usual seat.
                return rawKey("escape.letters", "Esc", RawKey.ESCAPE);
            case ES_QWERTY:
                // ñ took the home row's last cell and backspace took the period's: the period
                // lives here, with what Spanish needs under it. Esc is on the special-keys page.
                return spanishPeriodKey();
            case HE_STANDARD:
                // The letter rows are all letters: the period lives beside space.
                return hebrewPeriodKey();
            case AR_101:
                return arabicPeriodKey();
            case HY_EASTERN:
                return armenianPeriodKey();
            case TH_KEDMANEE:
                return thaiMaiyamokKey();
            case TH_PATTACHOTE:
            case HI_INSCRIPT:
                return rawKey("escape.letters", "Esc", RawKey.ESCAPE);
            default:
                return vacatedCell("layer");
        }
    }

    private static KeyboardLayout korean(boolean shifted) {
        List<List<SoftwareKeySpec>> rows = new ArrayList<>(3);
        rows.add(KeyboardLayout.row(
            consonant("bieup", shifted ? "ㅃ" : "ㅂ", shifted ? 8 : 7),
            consonant("jieut", shifted ? "ㅉ" : "ㅈ", shifted ? 13 : 12),
            consonant("digeut", shifted ? "ㄸ" : "ㄷ", shifted ? 4 : 3),
            consonant("giyeok", shifted ? "ㄲ" : "ㄱ", shifted ? 1 : 0),
            consonant("siot", shifted ? "ㅆ" : "ㅅ", shifted ? 10 : 9),
            vowel("yo", "ㅛ", 12),
            vowel("yeo", "ㅕ", 6),
            vowel("ya", "ㅑ", 2),
            vowel("ae", shifted ? "ㅒ" : "ㅐ", shifted ? 3 : 1),
            vowel("e", shifted ? "ㅖ" : "ㅔ", shifted ? 7 : 5)
        ));
        rows.add(KeyboardLayout.row(
            consonant("mieum", "ㅁ", 6),
            consonant("nieun", "ㄴ", 2),
            consonant("ieung", "ㅇ", 11),
            consonant("rieul", "ㄹ", 5),
            consonant("hieuh", "ㅎ", 18),
            vowel("o", "ㅗ", 8),
            vowel("eo", "ㅓ", 4),
            vowel("a", "ㅏ", 0),
            vowel("i", "ㅣ", 20),
            backspaceKey()
        ));
        rows.add(KeyboardLayout.row(
            shiftKey(shifted),
            consonant("kieuk", "ㅋ", 15),
            consonant("tieut", "ㅌ", 16),
            consonant("chieut", "ㅊ", 14),
            consonant("pieup", "ㅍ", 17),
            vowel("yu", "ㅠ", 17),
            vowel("u", "ㅜ", 13),
            vowel("eu", "ㅡ", 18),
            letterPeriodKey(), enterKey()
        ));
        return letterPage(KeyboardLayoutId.KO_DUBEOLSIK, shifted, rows, HOLDS_10_9_7);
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

    /**
     * The cell beside space on the pad page. It used to be a way back to the letters, which the
     * layout key beside it already does; it now finishes each mode's own keypad — the zero the
     * digits are missing, the tenth function key, the forward delete the arrows want.
     */
    private static SoftwareKeySpec padLayerCell(NumpadMode mode) {
        switch (mode) {
            case FUNCTIONS:
                return rawKey("pad.f10", "F10", RawKey.F10);
            case ARROWS:
                return rawKey("pad.del", "Del", RawKey.FORWARD_DELETE);
            default:
                return digit("pad.0", "0");
        }
    }

    /** One keypad cell: a digit, or an arrow when Num is on. */
    private static SoftwareKeySpec padCell(NumpadMode mode, int cell) {
        if (mode == NumpadMode.ARROWS) {
            return rawKey("arrow." + cell, ARROW_CELLS[cell], ARROW_KEYS[cell]);
        }
        return digit("num." + DIGIT_CELLS[cell], DIGIT_CELLS[cell]);
    }

    private static SoftwareKeySpec fnRawKey(int cell) {
        return rawKey("fn." + cell, FUNCTION_CELLS[cell], FUNCTION_KEYS[cell]);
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

    private static List<SoftwareKeySpec> bottomRow(SoftwareKeySpec layerKey) {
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

    private static SoftwareKeySpec numKey() {
        return SoftwareKeySpec.control("touch.numpad.numlock", "Num", ControlKey.NUMLOCK);
    }

    private static SoftwareKeySpec fnKey() {
        return SoftwareKeySpec.control("touch.numpad.fnlock", "Fn", ControlKey.FUNCTION_LOCK);
    }

    private static SoftwareKeySpec shiftKey(boolean active) {
        return SoftwareKeySpec.control(
            "touch.modifier.shift", active ? "⇧•" : "⇧", ControlKey.SHIFT);
    }

    private static SoftwareKeySpec enterKey() {
        return SoftwareKeySpec.enabled("touch.edit.enter", "⏎", SemanticInput.primaryAction());
    }

    private static SoftwareKeySpec backspaceKey() {
        return SoftwareKeySpec.enabled("touch.edit.backspace", "⌫", SemanticInput.deleteBackward());
    }

    /** Gives each row its own group of alternates, laid over that row's letter keys in order. */
    private static List<List<SoftwareKeySpec>> withHolds(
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

    private static SoftwareKeySpec letterPeriodKey() {
        return SoftwareKeySpec
            .enabled("touch.text.period", ".", SemanticInput.text("."))
            .withLongPress(",");
    }

    private static SoftwareKeySpec text(String id, String label) {
        return SoftwareKeySpec.enabled("touch.sym." + id, label, SemanticInput.text(label));
    }

    private static SoftwareKeySpec digit(String id, String value) {
        return SoftwareKeySpec.enabled("touch.sym." + id, value, SemanticInput.text(value));
    }

    private static SoftwareKeySpec rawKey(String id, String label, RawKey key) {
        return SoftwareKeySpec.enabled("touch.key." + id, label, SemanticInput.rawKey(key));
    }

    private static SoftwareKeySpec disabled(String id, String label) {
        return SoftwareKeySpec.disabled("touch.key." + id, label);
    }

    private static SoftwareKeySpec letter(String lowercase, boolean shifted) {
        return letter(lowercase, shifted, java.util.Locale.ROOT);
    }

    /** A letter key whose capital is made in {@code locale} — Turkish turns i into İ. */
    private static SoftwareKeySpec letter(String lowercase, boolean shifted, java.util.Locale locale) {
        String label = shifted ? capital(lowercase, locale) : lowercase;
        return SoftwareKeySpec.enabled("touch.en." + lowercase, label, SemanticInput.text(label));
    }

    /**
     * The one-character capital of a letter. Java's upper-casing of ß is "SS"; the keyboard wants
     * the capital letter ẞ, which German orthography has had since 2017.
     */
    private static String capital(String lowercase, java.util.Locale locale) {
        if ("ß".equals(lowercase)) {
            return "ẞ";
        }
        return lowercase.toUpperCase(locale);
    }

    private static SoftwareKeySpec consonant(String id, String label, int index) {
        return SoftwareKeySpec.enabled(
            "touch.ko2." + id, label, SemanticInput.jamo(SemanticJamo.contextualConsonant(index)));
    }

    private static SoftwareKeySpec vowel(String id, String label, int index) {
        return SoftwareKeySpec.enabled(
            "touch.ko2." + id, label, SemanticInput.jamo(SemanticJamo.vowel(index)));
    }
}
