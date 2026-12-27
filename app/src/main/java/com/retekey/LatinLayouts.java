package com.retekey;

import static com.retekey.LayoutKeys.HOLDS_10_10_6;
import static com.retekey.LayoutKeys.HOLDS_10_10_8;
import static com.retekey.LayoutKeys.HOLDS_10_9_7;
import static com.retekey.LayoutKeys.HOLDS_7_10_9;
import static com.retekey.LayoutKeys.HOLDS_9_10_7;
import static com.retekey.LayoutKeys.backspaceKey;
import static com.retekey.LayoutKeys.capital;
import static com.retekey.LayoutKeys.enterKey;
import static com.retekey.LayoutKeys.letter;
import static com.retekey.LayoutKeys.letterPage;
import static com.retekey.LayoutKeys.letterPeriodKey;
import static com.retekey.LayoutKeys.shiftKey;
import static com.retekey.LayoutKeys.withHolds;
import static com.retekey.ScriptLayouts.scriptPage;

import java.util.ArrayList;
import java.util.List;
import com.retekey.core.LatinAccents;
import com.retekey.core.SemanticInput;

/** The letter pages written in Latin letters, and the accents their keys hold. */
final class LatinLayouts {
    private LatinLayouts() {
    }

    // ---- Letter pages ----

    static KeyboardLayout english(boolean shifted) {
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
    static KeyboardLayout dvorak(boolean shifted) {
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
    static KeyboardLayout colemak(boolean shifted) {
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
    static KeyboardLayout qwertyWithAccents(
            KeyboardLayoutId id, boolean shifted, java.util.Map<String, String[]> accents) {
        return latinQwertyShape(id, shifted, "qwertyuiop", "asdfghjkl", "zxcvbnm", accents,
            java.util.Locale.ROOT);
    }

    /**
     * QWERTY's 10/9/7 shape with the letters given row by row — QWERTZ hands in its own top and
     * bottom rows — the accents held, and capitals made in {@code locale} (Turkish: i → İ, ı → I).
     */
    static KeyboardLayout latinQwertyShape(
            KeyboardLayoutId id, boolean shifted, String top, String home, String bottom,
            java.util.Map<String, String[]> accents, java.util.Locale locale) {
        return latinQwertyShape(id, shifted, top, home, bottom, null, accents, locale);
    }

    /**
     * The same, with a fourth letter row — a language whose own letters are too frequent to live
     * on flicks gets them as real keys, and the five-row geometry shortens every row to a fifth
     * of the same height (the owner's split, 2026-08-26). The flicks stay, so both paths work.
     */
    static KeyboardLayout latinQwertyShape(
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
    static KeyboardLayout spanish(boolean shifted) {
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
    static KeyboardLayout german(boolean shifted) {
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
    static KeyboardLayout turkish(boolean shifted) {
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
    static KeyboardLayout french(boolean shifted) {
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
     * Turkish F — the Turkish Standards Institution's own layout, designed in 1955 around the
     * letter frequencies of Turkish, and still the one Turkish typists are trained on. Ten columns
     * hold the first three rows' worth; q w x y ş b fall to a fourth row, as they do on the
     * Cyrillic pages.
     *
     * <p>Transcribed from Microsoft's layout table for KBDTUF
     * (learn.microsoft.com/globalization/keyboards/kbdtuf.html). Capitals follow Turkish: i → İ
     * and ı → I, which the locale-aware letter key already does.
     */
    static KeyboardLayout turkishF(boolean shifted) {
        return scriptPage(KeyboardLayoutId.TR_F, shifted, new java.util.Locale("tr"),
            new String[] {"fgğıodrnhp", "uieaütkml\b", "\u0001jövcçzs.\n", "yşbqwx«»—,"},
            LatinAccents.TURKISH);
    }

    /**
     * BÉPO on ten columns. Each hand keeps its letters in their order; what a twelve-column row has
     * too many of — the dead ^, w, ç, the comma — goes to a fourth row with ê, and ù and œ join
     * them there, since the screen has no AltGr. The other accents are flicks, as on AZERTY.
     */
    static KeyboardLayout bepo(boolean shifted) {
        java.util.Locale french = java.util.Locale.FRENCH;
        List<List<SoftwareKeySpec>> rows = new ArrayList<>(4);
        for (String letters : new String[] {"bépoèvdljz", "auiectsrnm", "àyxkqghf"}) {
            List<SoftwareKeySpec> row = new ArrayList<>(10);
            for (char c : letters.toCharArray()) {
                row.add(letter(String.valueOf(c), shifted, french));
            }
            if (row.size() < 10) {
                row.add(0, shiftKey(shifted));
                row.add(backspaceKey());
            }
            rows.add(KeyboardLayout.row(row.toArray(new SoftwareKeySpec[0])));
        }
        rows.add(KeyboardLayout.row(
            letter("ê", shifted, french), letter("w", shifted), letter("ç", shifted, french),
            letter("ù", shifted, french), letter("œ", shifted, french),
            bepoMark("apostrophe", shifted ? "'" : "’", shifted ? "’" : "'"),
            bepoMark("comma", shifted ? ";" : ",", shifted ? "," : ";"),
            shifted ? bepoMark("period", ":", ".") : frenchPeriodKey(),
            bepoMark("question", shifted ? "!" : "?", shifted ? "?" : "!"),
            enterKey()
        ));
        return letterPage(KeyboardLayoutId.FR_BEPO, shifted,
            withAccents(withHolds(rows, HOLDS_10_10_8), LatinAccents.FRENCH, shifted, french), null);
    }

    /** A mark on BÉPO's fourth row; Shift and a hold both give the one it is paired with. */
    private static SoftwareKeySpec bepoMark(String name, String text, String held) {
        return SoftwareKeySpec
            .enabled("touch.text." + name, text, SemanticInput.text(text))
            .withLongPress(held);
    }

    /** The French period: the comma below the finger's ways, the guillemets left and right. */
    private static SoftwareKeySpec frenchPeriodKey() {
        return SoftwareKeySpec
            .enabled("touch.text.period", ".", SemanticInput.text("."))
            .withLongPress(",")
            .withFlicks("«", ",", "»", "€");
    }

    /** The period the Spanish page keeps beside space, with the comma and the inverted marks under it. */
    static SoftwareKeySpec spanishPeriodKey() {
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
    static List<List<SoftwareKeySpec>> withAccents(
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
}
