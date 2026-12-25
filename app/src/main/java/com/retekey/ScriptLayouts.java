package com.retekey;

import static com.retekey.KeyboardLayouts.bottomRowCellFor;
import static com.retekey.LatinLayouts.withAccents;
import static com.retekey.LayoutKeys.COLUMNS;
import static com.retekey.LayoutKeys.HOLDS_10_9_7;
import static com.retekey.LayoutKeys.HOLDS_9_10_7;
import static com.retekey.LayoutKeys.HOLD_DIGITS;
import static com.retekey.LayoutKeys.HOLD_MARKS;
import static com.retekey.LayoutKeys.HOLD_SYMBOLS;
import static com.retekey.LayoutKeys.backspaceKey;
import static com.retekey.LayoutKeys.bottomRow;
import static com.retekey.LayoutKeys.consonant;
import static com.retekey.LayoutKeys.enterKey;
import static com.retekey.LayoutKeys.letter;
import static com.retekey.LayoutKeys.letterPage;
import static com.retekey.LayoutKeys.letterPeriodKey;
import static com.retekey.LayoutKeys.shiftKey;
import static com.retekey.LayoutKeys.vowel;
import static com.retekey.LayoutKeys.withHolds;

import java.util.ArrayList;
import java.util.List;
import com.retekey.core.LatinAccents;
import com.retekey.core.SemanticInput;

/** The letter pages of the other scripts, from Greek to Thai, and the phonetic page. */
final class ScriptLayouts {
    private ScriptLayouts() {
    }

    /**
     * Greek, each letter on the key its PC layout uses: the top row is {@code ; ς ε ρ τ υ θ ι ο π}
     * — the {@code ;} is the Greek question mark, on the very key that carries the tonos dead key
     * on a PC, and here it holds the ano teleia {@code ·}, Greek's semicolon. The tone vowels are
     * held under their plain vowels, the way the Latin pages hold their accents; capitals keep the
     * tonos (Ά), which is how dictionaries write them.
     */
    static KeyboardLayout greek(boolean shifted) {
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
    static KeyboardLayout ipa(boolean letters) {
        String[][] cells = letters ? IpaKeys.LETTERS : IpaKeys.SYMBOLS;
        List<List<SoftwareKeySpec>> rows = new ArrayList<>(3);
        rows.add(ipaRow(cells[0], null, null));
        rows.add(ipaRow(cells[1], null, backspaceKey()));
        rows.add(ipaRow(cells[2], shiftKey(letters), enterKey()));
        return letterPage(KeyboardLayoutId.ETC_IPA, letters, rows, null);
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
    static KeyboardLayout hebrew() {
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
    static KeyboardLayout persian() {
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
    static KeyboardLayout thai() {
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
    static KeyboardLayout hindi() {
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
    static KeyboardLayout russian(boolean shifted) {
        return scriptPage(KeyboardLayoutId.RU_JCUKEN, shifted, new java.util.Locale("ru"),
            new String[] {"йцукенгшщз", "фывапролд\b", "\u0001ячсмить.\n", "хъжэбюё«»—"},
            LatinAccents.RUSSIAN);
    }

    /** Ukrainian: the same frame with і ї є, and ґ beside them on the fourth row. */
    static KeyboardLayout ukrainian(boolean shifted) {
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
    static KeyboardLayout bulgarianBds(boolean shifted) {
        return scriptPage(KeyboardLayoutId.BG_BDS, shifted, new java.util.Locale("bg"),
            // ы is not a Bulgarian letter: BDS carries it for Russian text, on the shifted half
            // of one key, so it belongs on the physical table and not on a page of letters.
            new String[] {"уеишщксдзц", "ьяожгтнвм\b", "\u0001юйъэфхп.\n", "ачрлб«»—?!"},
            java.util.Collections.<String, String[]>emptyMap());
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
    static KeyboardLayout thaiPattachote() {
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
    static KeyboardLayout russianPhonetic(boolean shifted) {
        return scriptPage(KeyboardLayoutId.RU_PHONETIC, shifted, new java.util.Locale("ru"),
            // 10 + 9 + 7 + 7 = the alphabet's 33 letters, none of them on a hold.
            new String[] {"яшертыуиоп", "асдфгхйкл\b", "\u0001зжцвбнм.\n", "чщэёюъь«»—"},
            java.util.Collections.<String, String[]>emptyMap());
    }

    /** Bulgarian Phonetic — the layout Bulgarian phones actually use. */
    static KeyboardLayout bulgarian(boolean shifted) {
        return scriptPage(KeyboardLayoutId.BG_PHONETIC, shifted, new java.util.Locale("bg"),
            new String[] {"чшертъуиоп", "асдфгхйкл\b", "\u0001зжцвбнм.\n", "ящьюѝ«»—?!"},
            java.util.Collections.<String, String[]>emptyMap());
    }

    static KeyboardLayout macedonian(boolean shifted) {
        return scriptPage(KeyboardLayoutId.MK_STANDARD, shifted, new java.util.Locale("mk"),
            new String[] {"љњертѕуиоп", "асдфгхјкл\b", "\u0001зџцвбнм.\n", "шѓжчќѝ«»—,"},
            java.util.Collections.<String, String[]>emptyMap());
    }

    static KeyboardLayout serbian(boolean shifted) {
        return scriptPage(KeyboardLayoutId.SR_CYRILLIC, shifted, new java.util.Locale("sr"),
            new String[] {"љњертзуиоп", "асдфгхјкл\b", "\u0001ѕџцвбнм.\n", "шђжчћ«»—,!"},
            java.util.Collections.<String, String[]>emptyMap());
    }

    /**
     * Arabic on the 101 layout's positions, in visual left-to-right (it reads from ض at the top
     * right); the Shift layer's tashkil and hamza forms ride the flicks where the 101 puts them.
     */
    static KeyboardLayout arabic() {
        return scriptPage(KeyboardLayoutId.AR_101, false, java.util.Locale.ROOT,
            new String[] {"حخهعغفقثصض", "منتالبيسش\b", "ظزوةىرؤءئ\n", "»«إأآذطكدج"},
            LatinAccents.ARABIC);
    }

    /** Urdu on the phonetic layout's positions; the Shift layer's letters ride the flicks. */
    static KeyboardLayout urdu() {
        return scriptPage(KeyboardLayoutId.UR_PHONETIC, false, java.util.Locale.ROOT,
            new String[] {"حجبتپٹدھصط", "یکاہلنروم\b", "عغشسےفق۔،\n", "ڑڈثذژزخچگں"},
            LatinAccents.URDU);
    }

    static KeyboardLayout georgian() {
        return scriptPage(KeyboardLayoutId.KA_QWERTY, false, java.util.Locale.ROOT,
            new String[] {"ღჯუკენგშწზ", "ფძვთაპროლ\b", "ჭჩყსმიტხ.\n", "ცდჟქბჰ„“–—"},
            java.util.Collections.<String, String[]>emptyMap());
    }

    /** Armenian (Eastern): ռ rides ր, and the everyday ligature և rides ե. */
    static KeyboardLayout armenian(boolean shifted) {
        return scriptPage(KeyboardLayoutId.HY_EASTERN, shifted, new java.util.Locale("hy"),
            new String[] {"խւէրտեըիոպ", "ասդֆքհճկլ\b", "\u0001զցգվբնմշ\n", "չջթփղծձյօժ"},
            LatinAccents.ARMENIAN);
    }

    /** The Arabic period: the Arabic comma held, «» ؟ ؛ on the flicks. */
    static SoftwareKeySpec arabicPeriodKey() {
        return SoftwareKeySpec
            .enabled("touch.text.period.letters", ".", SemanticInput.text("."))
            .withLongPress("،")
            .withFlicks("«", "؟", "»", "؛");
    }

    /** The Armenian full stop ։, with the western period held and the marks on the flicks. */
    static SoftwareKeySpec armenianPeriodKey() {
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
    static KeyboardLayout scriptPage(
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
    static SoftwareKeySpec thaiMaiyamokKey() {
        return SoftwareKeySpec
            .enabled("touch.text.maiyamok", "ๆ", SemanticInput.text("ๆ"))
            .withLongPress("ฯ")
            .withFlicks("\"", "ฯ", "\"", "฿");
    }

    /** The Hebrew period: the comma held, and geresh, gershayim and maqaf on the flicks. */
    static SoftwareKeySpec hebrewPeriodKey() {
        return SoftwareKeySpec
            .enabled("touch.text.period.letters", ".", SemanticInput.text("."))
            .withLongPress(",")
            .withFlicks("׳", "״", "־", "₪");
    }

    static KeyboardLayout korean(boolean shifted) {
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
}
