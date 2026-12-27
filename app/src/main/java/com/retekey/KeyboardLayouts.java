package com.retekey;

import static com.retekey.LatinLayouts.colemak;
import static com.retekey.LatinLayouts.dvorak;
import static com.retekey.LatinLayouts.english;
import static com.retekey.LatinLayouts.bepo;
import static com.retekey.LatinLayouts.french;
import static com.retekey.LatinLayouts.german;
import static com.retekey.LatinLayouts.latinQwertyShape;
import static com.retekey.LatinLayouts.qwertyWithAccents;
import static com.retekey.LatinLayouts.spanish;
import static com.retekey.LatinLayouts.spanishPeriodKey;
import static com.retekey.LatinLayouts.turkish;
import static com.retekey.LatinLayouts.turkishF;
import static com.retekey.LayoutKeys.COLUMNS;
import static com.retekey.LayoutKeys.HOLDS_10_9_7;
import static com.retekey.LayoutKeys.HOLD_DIGITS;
import static com.retekey.LayoutKeys.SPACE_COLUMN_SPAN;
import static com.retekey.LayoutKeys.backspaceKey;
import static com.retekey.LayoutKeys.digit;
import static com.retekey.LayoutKeys.enterKey;
import static com.retekey.LayoutKeys.hanjaKey;
import static com.retekey.LayoutKeys.layoutToggleKey;
import static com.retekey.LayoutKeys.letterPage;
import static com.retekey.LayoutKeys.rawKey;
import static com.retekey.LayoutKeys.shiftKey;
import static com.retekey.LayoutKeys.specialCharsKey;
import static com.retekey.LayoutKeys.vacatedCell;
import static com.retekey.LayoutPads.padLayout;
import static com.retekey.PageLayouts.menu;
import static com.retekey.PageLayouts.specialChars;
import static com.retekey.PageLayouts.specialKeys;
import static com.retekey.PhoneLayouts.phone;
import static com.retekey.ScriptLayouts.arabic;
import static com.retekey.ScriptLayouts.arabicPeriodKey;
import static com.retekey.ScriptLayouts.armenian;
import static com.retekey.ScriptLayouts.armenianPeriodKey;
import static com.retekey.ScriptLayouts.bulgarian;
import static com.retekey.ScriptLayouts.bulgarianBds;
import static com.retekey.ScriptLayouts.georgian;
import static com.retekey.ScriptLayouts.greek;
import static com.retekey.ScriptLayouts.hebrew;
import static com.retekey.ScriptLayouts.hebrewPeriodKey;
import static com.retekey.ScriptLayouts.hindi;
import static com.retekey.ScriptLayouts.ipa;
import static com.retekey.ScriptLayouts.korean;
import static com.retekey.ScriptLayouts.macedonian;
import static com.retekey.ScriptLayouts.persian;
import static com.retekey.ScriptLayouts.russian;
import static com.retekey.ScriptLayouts.russianPhonetic;
import static com.retekey.ScriptLayouts.serbian;
import static com.retekey.ScriptLayouts.thai;
import static com.retekey.ScriptLayouts.thaiMaiyamokKey;
import static com.retekey.ScriptLayouts.thaiPattachote;
import static com.retekey.ScriptLayouts.ukrainian;
import static com.retekey.ScriptLayouts.urdu;

import java.util.ArrayList;
import java.util.List;
import com.retekey.core.ControlKey;
import com.retekey.core.LatinAccents;
import com.retekey.core.RawKey;
import com.retekey.core.SemanticInput;

/**
 * The layout for an id, a Shift state and a numbers row, built once and kept.
 *
 * <p>Every page stands on one orthogonal ten-column grid where a key takes one column and the space
 * bar three, so a key keeps its place across a language switch. The pages themselves are in
 * {@link LatinLayouts}, {@link ScriptLayouts}, {@link PhoneLayouts} and {@link PageLayouts}, over
 * the keys they share in {@link LayoutKeys} and {@link LayoutPads}.
 */
public final class KeyboardLayouts {
    /** What the numbers row holds, digit by digit: what Shift makes of it on a US keyboard. */
    private static final String NUMBER_ROW_HOLDS = "!@#$%^&*()";

    static final java.util.Map<KeyboardLayoutId, KeyboardLayout> BASE_CACHE =
        new java.util.EnumMap<>(KeyboardLayoutId.class);

    private static final java.util.Map<KeyboardLayoutId, KeyboardLayout> SHIFTED_CACHE =
        new java.util.EnumMap<>(KeyboardLayoutId.class);

    static final java.util.Map<KeyboardLayoutId, KeyboardLayout> BASE_NUMBER_ROW_CACHE =
        new java.util.EnumMap<>(KeyboardLayoutId.class);

    private static final java.util.Map<KeyboardLayoutId, KeyboardLayout> SHIFTED_NUMBER_ROW_CACHE =
        new java.util.EnumMap<>(KeyboardLayoutId.class);

    private static NumberRowHolds numberRowHolds = NumberRowHolds.DEFAULTS;

    private static List<SoftwareKeySpec> numberRowKeys = buildNumberRow(numberRowHolds);

    private static volatile int numberRowRevision;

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

    /** Counts the changes to the numbers row, for what is drawn or touched against an older one. */
    static int numberRowRevision() {
        return numberRowRevision;
    }

    /** Sets what holding each number does; the pages with the row are built again if it changed. */
    static void setNumberRowHolds(NumberRowHolds holds) {
        synchronized (BASE_CACHE) {
            if (numberRowHolds.equals(holds)) {
                return;
            }
            numberRowHolds = holds;
            numberRowKeys = buildNumberRow(holds);
            BASE_NUMBER_ROW_CACHE.clear();
            SHIFTED_NUMBER_ROW_CACHE.clear();
            numberRowRevision++;
        }
    }

    private static List<SoftwareKeySpec> buildNumberRow(NumberRowHolds holds) {
        SoftwareKeySpec[] keys = new SoftwareKeySpec[HOLD_DIGITS.length()];
        for (int i = 0; i < HOLD_DIGITS.length(); i++) {
            String value = String.valueOf(HOLD_DIGITS.charAt(i));
            SoftwareKeySpec key = digit("row." + value, value);
            SoftwareKeySpec symbol =
                key.withLongPress(String.valueOf(NUMBER_ROW_HOLDS.charAt(i)));
            NumberRowHold hold = holds.at(i);
            switch (hold.kind()) {
                case SYMBOL:
                    keys[i] = symbol;
                    break;
                case REPEAT:
                    keys[i] = key;
                    break;
                case NOTHING:
                    keys[i] = symbol.withoutLongPress();
                    break;
                default:
                    keys[i] = key.withHoldAction(hold);
                    break;
            }
        }
        return KeyboardLayout.row(keys);
    }

    static KeyboardLayout prependNumberRow(KeyboardLayout base) {
        boolean stripAsciiDigitHolds = base.id() != KeyboardLayoutId.ETC_USER;
        List<List<SoftwareKeySpec>> rows = new ArrayList<>(base.rows().size() + 1);
        synchronized (BASE_CACHE) {
            rows.add(numberRowKeys);
        }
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
            case FR_BEPO:
                return bepo(shifted);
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

    public static KeyboardLayoutId otherLetters(KeyboardLayoutId id) {
        return id == KeyboardLayoutId.EN_QWERTY
            ? KeyboardLayoutId.KO_DUBEOLSIK
            : KeyboardLayoutId.EN_QWERTY;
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

    private static UserLayout cachedUserSource;

    private static int cachedUserRevision = -1;

    private static int cachedUserRowRevision = -1;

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
        int rowRev = numberRowRevision;
        if (cachedUserSource != installed || cachedUserRevision != rev
                || cachedUserRowRevision != rowRev) {
            cachedUserRowRevision = rowRev;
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

    /**
     * What a letter page puts in the cell beside space — the one the pad key left when the keypad
     * moved onto a hold. Each layout gets the key its own users reach for: 한자 on 2-beolsik, and
     * Esc on the Latin layouts, where it saves a trip to the keypad page every time vi is opened
     * over ssh. A layout with no obvious answer leaves it empty rather than inventing one.
     */
    static SoftwareKeySpec bottomRowCellFor(KeyboardLayoutId id) {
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
            case FR_BEPO:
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
}
