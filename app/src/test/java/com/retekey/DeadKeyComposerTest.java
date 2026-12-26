package com.retekey;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;
import org.junit.Test;
import com.retekey.core.DeadKey;
import com.retekey.core.DeadKeyComposer;
import com.retekey.core.DispatchResult;
import com.retekey.core.HangulInputProcessor;
import com.retekey.core.HardwareSemanticMapper;
import com.retekey.core.KeyAction;
import com.retekey.core.SemanticInput;

/** Dead keys on a physical keyboard: from the key's position to what the editor receives. */
public final class DeadKeyComposerTest {

    /** Types US key positions ("+" before one holds Shift) and answers what was committed. */
    private static String typed(KeyboardLayoutId id, String... keys) {
        HardwareSemanticMapper mapper = HardwareLayoutTables.of(id);
        assertNotNull(mapper);
        HangulInputProcessor processor = new HangulInputProcessor(() -> null);
        processor.setLatinComposer(new DeadKeyComposer());
        StringBuilder committed = new StringBuilder();
        String preedit = "";
        for (String key : keys) {
            boolean shift = key.startsWith("+");
            String name = shift ? key.substring(1) : key;
            SemanticInput input = mapper.map("hardware." + name, shift);
            if (input == null) {
                // What Android's own US map types there, which is how an unmapped key arrives.
                String us = name.equals("space") ? " " : name.substring(name.length() - 1);
                input = SemanticInput.text(shift ? us.toUpperCase(java.util.Locale.ROOT) : us);
            }
            DispatchResult result = processor.process(input);
            for (KeyAction action : result.actions()) {
                if (action.kind() == KeyAction.Kind.COMMIT_TEXT) {
                    committed.append(action.text());
                    preedit = "";
                } else if (action.kind() == KeyAction.Kind.SET_COMPOSING_TEXT) {
                    preedit = action.text();
                }
            }
        }
        return preedit.isEmpty() ? committed.toString() : committed + "[" + preedit + "]";
    }

    @Test
    public void eachLayoutsAccentsSitWhereItsWindowsLayoutHasThem() {
        assertEquals("êë", typed(KeyboardLayoutId.FR_AZERTY,
            "keycode.71", "key.e", "+keycode.71", "key.e"));
        assertEquals("áàâ", typed(KeyboardLayoutId.DE_QWERTZ,
            "keycode.70", "key.a", "+keycode.70", "key.a", "keycode.68", "key.a"));
        assertEquals("àÂéü", typed(KeyboardLayoutId.ES_QWERTY, "keycode.71", "key.a",
            "+keycode.71", "+key.a", "keycode.75", "key.e", "+keycode.75", "key.u"));
        assertEquals("áàãô", typed(KeyboardLayoutId.PT_QWERTY, "keycode.72", "key.a",
            "+keycode.72", "key.a", "keycode.73", "key.a", "+keycode.73", "key.o"));
        assertEquals("îâ", typed(KeyboardLayoutId.TR_QWERTY,
            "+keycode.10", "key.i", "+keycode.10", "key.a"));
        assertEquals("â", typed(KeyboardLayoutId.TR_F, "+keycode.10", "key.f"));
        assertEquals("άϊΐ", typed(KeyboardLayoutId.EL_QWERTY, "keycode.74", "key.a",
            "+keycode.74", "key.i", "+key.w", "key.i"));
    }

    @Test
    public void polishTypesAllNineLettersFromTheTilde() {
        StringBuilder all = new StringBuilder();
        for (char base : "acelnosxz".toCharArray()) {
            all.append(typed(KeyboardLayoutId.PL_QWERTY, "+keycode.68", "key." + base));
        }
        assertEquals("ąćęłńóśźż", all.toString());
        // A path in a shell is still a path.
        assertEquals("~/", typed(KeyboardLayoutId.PL_QWERTY, "+keycode.68", "/"));
    }

    @Test
    public void anAccentThatJoinsNothingIsTypedAsItself() {
        assertEquals("[^]", typed(KeyboardLayoutId.FR_AZERTY, "keycode.71"));
        assertEquals("^", typed(KeyboardLayoutId.FR_AZERTY, "keycode.71", "space"));
        assertEquals("^t", typed(KeyboardLayoutId.FR_AZERTY, "keycode.71", "key.t"));
        // Pressed twice it types both and nothing is left waiting, as on Windows.
        assertEquals("^^e", typed(KeyboardLayoutId.FR_AZERTY, "keycode.71", "keycode.71", "key.e"));
    }

    @Test
    public void russianPhoneticReachesEveryLetterOfItsPage() {
        assertEquals("ч", typed(KeyboardLayoutId.RU_PHONETIC, "key.c", "key.h"));
        assertEquals("щ", typed(KeyboardLayoutId.RU_PHONETIC, "key.s", "key.c"));
        assertEquals("Ш", typed(KeyboardLayoutId.RU_PHONETIC, "+key.s", "key.h"));
        assertEquals("юяёэ", typed(KeyboardLayoutId.RU_PHONETIC, "key.y", "key.u", "key.j",
            "key.a", "key.y", "key.o", "key.j", "key.e"));
        // A word ending in с keeps the space after it.
        assertEquals("нас т", typed(KeyboardLayoutId.RU_PHONETIC,
            "key.n", "key.a", "key.s", "space", "key.t"));

        TreeSet<String> reached = new TreeSet<>();
        List<String> keys = new ArrayList<>();
        for (char c = 'a'; c <= 'z'; c++) {
            keys.add("key." + c);
        }
        keys.add("keycode.68");
        keys.add("keycode.75");
        for (String key : keys) {
            SemanticInput input =
                HardwareLayoutTables.of(KeyboardLayoutId.RU_PHONETIC).map("hardware." + key, false);
            if (input == null) {
                continue;
            }
            reached.add(DeadKey.plain(input.text()));
            for (String second : keys) {
                String pair = typed(KeyboardLayoutId.RU_PHONETIC, key, second);
                if (pair.length() == 1) {
                    reached.add(pair);
                }
            }
        }
        for (char c = 'а'; c <= 'я'; c++) {
            assertTrue("reaches " + c, reached.contains(String.valueOf(c)));
        }
        assertTrue(reached.contains("ё"));
    }

    @Test
    public void capsLockCapitalisesALetterThatWaitsAndLeavesAnAccentAlone() {
        assertEquals(DeadKey.RU_ES_CAPITAL.marker(), HardwareLayoutTables.of(
            KeyboardLayoutId.RU_PHONETIC).map("hardware.key.s", false, true).text());
        assertEquals(DeadKey.CIRCUMFLEX.marker(), HardwareLayoutTables.of(
            KeyboardLayoutId.FR_AZERTY).map("hardware.keycode.71", false, true).text());
    }

    @Test
    public void backspaceDropsTheWaitingAccentAndAFlushKeepsIt() {
        DeadKeyComposer composer = new DeadKeyComposer();
        assertNull(composer.backspace());
        composer.input(DeadKey.ACUTE.marker());
        assertTrue(composer.isComposing());
        assertEquals("", composer.backspace().preedit);
        assertFalse(composer.isComposing());
        composer.input(DeadKey.ACUTE.marker());
        assertEquals("´", composer.flush());
        assertFalse(composer.isComposing());
        assertFalse("ordinary letters are not its business", composer.accepts("e"));
    }

    @Test
    public void aMarkerNeverReachesTheEditor() {
        // No composer installed: the accent is typed, not the private-use pair standing for it.
        HangulInputProcessor bare = new HangulInputProcessor(() -> null);
        DispatchResult result = bare.process(SemanticInput.text(DeadKey.TILDE.marker()));
        assertEquals("~", result.actions().get(result.actions().size() - 1).text());
    }

    @Test
    public void theNotepadJoinsThemToo() {
        final StringBuilder note = new StringBuilder();
        final int[] composing = {0};
        NotepadTyping.Sink sink = new NotepadTyping.Sink() {
            @Override
            public void typeComposed(String commit, String preedit) {
                note.setLength(note.length() - composing[0]);
                note.append(commit).append(preedit);
                composing[0] = preedit.length();
            }

            @Override
            public void type(String text) {
                note.append(text);
            }

            @Override
            public void endComposition() {
                composing[0] = 0;
            }
        };
        NotepadTyping typing = new NotepadTyping();
        typing.text(sink, NotepadTyping.Latin.NONE, DeadKey.ACUTE.marker());
        assertEquals("´", note.toString());
        typing.text(sink, NotepadTyping.Latin.NONE, "e");
        typing.text(sink, NotepadTyping.Latin.NONE, "t");
        assertEquals("ét", note.toString());
        typing.text(sink, NotepadTyping.Latin.NONE, DeadKey.ACUTE.marker());
        assertTrue(typing.backspaceLatin(sink));
        assertEquals("ét", note.toString());
    }
}
