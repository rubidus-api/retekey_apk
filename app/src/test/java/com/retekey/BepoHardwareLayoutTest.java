package com.retekey;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.retekey.core.DeadKey;
import com.retekey.core.DeadKeyComposer;
import com.retekey.core.HardwareSemanticMapper;
import com.retekey.core.LatinComposer;
import com.retekey.core.SemanticInput;
import org.junit.Test;

/** BÉPO 1.1 from the key's position to the text; "+" holds Shift and "~" AltGr. */
public final class BepoHardwareLayoutTest {
    private static final HardwareSemanticMapper BEPO =
        HardwareLayoutTables.of(KeyboardLayoutId.FR_BEPO);

    private static String on(String key, boolean caps) {
        boolean altGr = key.startsWith("~");
        String rest = altGr ? key.substring(1) : key;
        boolean shift = rest.startsWith("+");
        String id = "hardware." + (shift ? rest.substring(1) : rest);
        SemanticInput input = altGr ? BEPO.mapAltGr(id, shift, caps) : BEPO.map(id, shift, caps);
        return input == null ? null : input.text();
    }

    private static String typed(String... keys) {
        DeadKeyComposer composer = new DeadKeyComposer();
        StringBuilder out = new StringBuilder();
        for (String key : keys) {
            String text = key.equals("space") ? " " : on(key, false);
            assertNotNull(key, text);
            if (composer.accepts(text)) {
                LatinComposer.Result result = composer.input(text);
                out.append(result.commit);
            } else {
                out.append(text);
            }
        }
        return out + (composer.isComposing() ? "[" + composer.preeditText() + "]" : "");
    }

    private static String row(String prefix, String... keys) {
        StringBuilder out = new StringBuilder();
        for (String key : keys) {
            out.append(DeadKey.plain(on(prefix + key, false)));
        }
        return out.toString();
    }

    private static final String[] TOP = {"key.q", "key.w", "key.e", "key.r", "key.t", "key.y",
        "key.u", "key.i", "key.o", "key.p", "keycode.71", "keycode.72"};
    private static final String[] HOME = {"key.a", "key.s", "key.d", "key.f", "key.g", "key.h",
        "key.j", "key.k", "key.l", "keycode.74", "keycode.75", "keycode.73"};
    private static final String[] BOTTOM = {"iso102", "key.z", "key.x", "key.c", "key.v", "key.b",
        "key.n", "key.m", "keycode.55", "keycode.56", "keycode.76"};
    private static final String[] DIGITS = {"keycode.68", "keycode.8", "keycode.9", "keycode.10",
        "keycode.11", "keycode.12", "keycode.13", "keycode.14", "keycode.15", "keycode.16",
        "keycode.7", "keycode.69", "keycode.70"};

    @Test
    public void theRowsReadAsTheStandardDrawsThem() {
        assertEquals("$\"«»()@+-/*=%", row("", DIGITS));
        assertEquals("#1234567890°`", row("+", DIGITS));
        assertEquals("–—<>[]^±−÷×≠‰", row("~", DIGITS));
        assertEquals("bépoè^vdljzw", row("", TOP));
        assertEquals("BÉPOÈ!VDLJZW", row("+", TOP));
        assertEquals("auie,ctsrnmç", row("", HOME));
        assertEquals("AUIE;CTSRNMÇ", row("+", HOME));
        assertEquals("êàyx.k’qghf", row("", BOTTOM));
        assertEquals("ÊÀYX:K?QGHF", row("+", BOTTOM));
        assertEquals("æù¨€'¸ᵉß˘~¯", row("~", HOME).substring(0, 11));
        assertEquals("/\\{}…~¿°µ.˛", row("~", BOTTOM));
        assertEquals("|´&œ`¡ˇ∞/", row("~", TOP).substring(0, 9));
        assertEquals("ÆÙ˙¤,©™ſ®", row("~+", HOME).substring(0, 9));
    }

    @Test
    public void theSpaceBarHasTheFrenchSpaces() {
        assertNull("a plain space is the editor's own key", on("keycode.62", false));
        assertEquals("\u202F", on("+keycode.62", false));
        assertEquals("_", on("~keycode.62", false));
        assertEquals("\u00A0", on("~+keycode.62", false));
    }

    @Test
    public void capsLockIsTheLayoutsOwn() {
        assertEquals("É", on("key.w", true));
        assertEquals("é", on("+key.w", true));
        assertEquals("the digits, as BÉPO has it", "1", on("keycode.8", true));
        assertEquals(",", on("key.g", true));
        assertEquals("Œ", on("~key.r", true));
        assertEquals("&", on("~key.e", true));
    }

    @Test
    public void accentsGoOnEveryLetterThatHasThem() {
        // ^ then e; ´ then a; ˇ then s; ¸ then s; ˛ then e; ˚ then u; ~ then n
        assertEquals("êášşęůñ", typed("key.y", "key.f", "~key.w", "key.a", "~key.u", "key.k",
            "~key.h", "key.k", "~keycode.76", "key.f", "~key.m", "key.s", "~keycode.74",
            "keycode.74"));
        assertEquals("łđ", typed("~key.o", "key.o", "~keycode.71", "key.i"));
        assertEquals("ș", typed("~+key.g", "key.k"));
    }

    @Test
    public void accentsStackInEitherOrderAndTwiceIsAnother() {
        assertEquals("ếế", typed("key.y", "~key.w", "key.f", "~key.w", "key.y", "key.f"));
        assertEquals("ế", typed("~key.w", "iso102"));
        assertEquals("őȁạ", typed("~key.w", "~key.w", "key.r", "~key.t", "~key.t", "key.a",
            "~+key.d", "~+key.d", "key.a"));
        assertEquals("²₂", typed("~key.j", "+keycode.9", "~key.j", "~key.j", "+keycode.9"));
        assertEquals("ά", typed("~keycode.55", "~key.w", "key.a"));
        assertEquals("[^´]", typed("key.y", "~key.w"));
    }

    @Test
    public void whatDoesNotJoinIsTypedAsItself() {
        assertEquals("^", typed("key.y", "space"));
        assertEquals("ß", typed("~key.k", "space"));
        assertEquals("ß", typed("~key.k", "key.k"));
        assertEquals("^b", typed("key.y", "key.q"));
        assertEquals("μ€₿", typed("~keycode.55", "keycode.75", "~key.f", "~+key.f", "key.q"));
    }

    @Test
    public void onlyBepoTakesTheRightAltAndTheIsoKey() {
        assertTrue(BEPO.hasAltGr());
        assertTrue(BEPO.claims(KeyEventNormalizer.ISO_102));
        assertFalse("Enter stays Enter under AltGr", BEPO.claims("hardware.keycode.66"));
        for (KeyboardLayoutId id : LetterLayouts.ALL) {
            if (id == KeyboardLayoutId.FR_BEPO) {
                continue;
            }
            HardwareSemanticMapper other = HardwareLayoutTables.of(id);
            assertFalse(id.name(), other != null && (other.hasAltGr()
                || other.claims(KeyEventNormalizer.ISO_102)));
        }
        assertFalse(HardwareSemanticMapper.none().hasAltGr());
    }

    @Test
    public void lettersOfTheirOwnKeepTheirAccents() {
        // / on ó, and ´ on ø, are the same letter; hooks on consonants, the second one on twice
        assertEquals("ǿǿ", typed("~key.o", "~key.w", "key.r", "~key.w", "~key.o", "key.r"));
        assertEquals("ɖɗɓ", typed("~+key.n", "key.i", "~+key.n", "~+key.n", "key.i",
            "~+key.n", "key.q"));
        assertEquals("≤→→‐", typed("~key.i", "~+keycode.11", "~key.i", "~keycode.13",
            "~key.i", "key.y", "~key.k", "~keycode.15"));
        assertEquals("a no-break space ends an accent too", "´",
            typed("~key.w", "~+keycode.62"));
    }

    @Test
    public void thePageHasTheLayoutsLettersInTheirOrder() {
        KeyboardLayout page = KeyboardLayouts.of(KeyboardLayoutId.FR_BEPO, false);
        assertEquals("bépoèvdljz", labels(page, 0));
        assertEquals("auiectsrnm", labels(page, 1));
        assertEquals("⇧àyxkqghf⌫", labels(page, 2));
        assertEquals("êwçùœ’,.?⏎", labels(page, 3));
        KeyboardLayout shifted = KeyboardLayouts.of(KeyboardLayoutId.FR_BEPO, true);
        assertEquals("BÉPOÈVDLJZ", labels(shifted, 0));
        assertEquals("ÊWÇÙŒ';:!⏎", labels(shifted, 3));
        assertTrue(LetterLayouts.ALL.contains(KeyboardLayoutId.FR_BEPO));
        // Every letter of the keyboard is on the page.
        String all = labels(page, 0) + labels(page, 1) + labels(page, 2) + labels(page, 3);
        for (String[] keys : new String[][] {TOP, HOME, BOTTOM}) {
            for (String letter : row("", keys).split("")) {
                assertTrue(letter, letter.equals("^") || all.contains(letter));
            }
        }
    }

    @Test
    public void theRemotePageDrawsADeadKeyAsItsAccent() {
        assertEquals("^", RemoteDesktopLayouts.letterCap(KeyboardLayoutId.FR_BEPO, 'y', false));
        assertEquals("΅", RemoteDesktopLayouts.letterCap(KeyboardLayoutId.EL_QWERTY, 'w', true));
    }

    private static String labels(KeyboardLayout page, int row) {
        StringBuilder out = new StringBuilder();
        for (SoftwareKeySpec key : page.rows().get(row)) {
            out.append(key.label());
        }
        return out.toString();
    }

    @Test
    public void everyDeadKeyHasAMarkerOfItsOwn() {
        for (DeadKey dead : DeadKey.values()) {
            assertEquals(dead, DeadKey.of(dead.marker()));
        }
    }
}
