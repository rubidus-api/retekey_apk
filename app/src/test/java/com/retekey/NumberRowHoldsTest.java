package com.retekey;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import org.junit.After;
import org.junit.Test;
import com.retekey.core.ControlKey;
import com.retekey.core.KeyModifier;
import com.retekey.core.RawKey;

/** What holding a number does: the row's own setting, each number's, and the way back. */
public final class NumberRowHoldsTest {
    @After
    public void putTheRowBack() {
        KeyboardLayouts.setNumberRowHolds(NumberRowHolds.DEFAULTS);
    }

    @Test
    public void untouchedEveryNumberHoldsItsSymbol() {
        NumberRowHolds holds = NumberRowHolds.parse(null, new String[10]);
        assertEquals(NumberRowHolds.DEFAULTS, holds);
        KeyboardLayouts.setNumberRowHolds(holds);
        List<SoftwareKeySpec> row = row(KeyboardLayoutId.EN_QWERTY);
        for (int i = 0; i < 10; i++) {
            assertEquals(Collections.singletonList(String.valueOf("!@#$%^&*()".charAt(i))),
                row.get(i).longPressTexts());
            assertEquals(KeyHoldPolicy.Action.HOLD, KeyHoldPolicy.actionFor(row.get(i), true));
        }
    }

    @Test
    public void theWholeRowCanRepeatInstead() {
        KeyboardLayouts.setNumberRowHolds(NumberRowHolds.parse("repeat", new String[10]));
        for (KeyboardLayoutId id : new KeyboardLayoutId[] {KeyboardLayoutId.EN_QWERTY,
                KeyboardLayoutId.SPECIAL_CHARS, KeyboardLayoutId.ETC_USER,
                KeyboardLayoutId.TH_KEDMANEE}) {
            for (SoftwareKeySpec key : row(id)) {
                assertFalse(key.hasLongPress());
                assertEquals(KeyHoldPolicy.Action.REPEAT, KeyHoldPolicy.actionFor(key, true));
                assertEquals("auto-repeat switched off is off here too",
                    KeyHoldPolicy.Action.NONE, KeyHoldPolicy.actionFor(key, false));
            }
        }
    }

    @Test
    public void oneNumberCanDifferFromTheRow() {
        String[] each = new String[10];
        each[0] = NumberRowHold.control(ControlKey.CTRL).stored();
        each[1] = NumberRowHold.REPEAT.stored();
        each[2] = NumberRowHold.NOTHING.stored();
        each[9] = NumberRowHold.lock(ControlKey.SHIFT).stored();
        KeyboardLayouts.setNumberRowHolds(NumberRowHolds.parse("symbol", each));
        List<SoftwareKeySpec> row = row(KeyboardLayoutId.KO_DUBEOLSIK);
        assertEquals(NumberRowHold.control(ControlKey.CTRL), row.get(0).holdAction());
        assertEquals("Ctrl", row.get(0).longPressHint());
        assertEquals(KeyHoldPolicy.Action.HOLD, KeyHoldPolicy.actionFor(row.get(0), true));
        assertFalse(KeyHoldPolicy.repeatsOnHold(row.get(0)));
        assertEquals(KeyHoldPolicy.Action.REPEAT, KeyHoldPolicy.actionFor(row.get(1), true));
        assertEquals("nothing is nothing, not a repeat",
            KeyHoldPolicy.Action.NONE, KeyHoldPolicy.actionFor(row.get(2), true));
        assertEquals("$", row.get(3).longPressTexts().get(0));
        assertEquals(NumberRowHold.lock(ControlKey.SHIFT), row.get(9).holdAction());
        for (int i = 0; i < 10; i++) {
            assertEquals("a tap is still the number", "1234567890".substring(i, i + 1),
                row.get(i).semanticInput().text());
        }
    }

    @Test
    public void everyChoiceIsReadBackAsItWasStored() {
        for (NumberRowHold hold : NumberRowHold.choices()) {
            assertEquals(hold, NumberRowHold.parse(hold.stored()));
        }
        NumberRowHold text = NumberRowHold.slot(BarSlot.text("a,b\n:c", "me"));
        NumberRowHold chord = NumberRowHold.slot(BarSlot.chord(
            RawKey.LEFT, EnumSet.of(KeyModifier.CTRL, KeyModifier.SHIFT), null));
        assertEquals(text, NumberRowHold.parse(text.stored()));
        assertEquals(chord, NumberRowHold.parse(chord.stored()));
        assertEquals("me", text.corner());
    }

    @Test
    public void whatCannotBeReadFollowsTheRow() {
        for (String bad : new String[] {null, "", "x", "control:", "control:NOPE", "lock:COPY",
                "control:REMOTE_DESKTOP", "slot:", "slot:junk"}) {
            assertNull(bad, NumberRowHold.parse(bad));
        }
        assertEquals(NumberRowHolds.DEFAULTS, NumberRowHolds.parse("junk", new String[] {"x"}));
        assertEquals(NumberRowHolds.DEFAULTS, NumberRowHolds.parse(null, null));
    }

    @Test
    public void theCornerStaysShort() {
        for (NumberRowHold hold : NumberRowHold.choices()) {
            String corner = hold.corner();
            assertTrue(hold.stored(), corner == null || corner.length() <= 5);
        }
        assertEquals("abcd", NumberRowHold.slot(BarSlot.text("abcdefgh", null)).corner());
        assertNotNull(NumberRowHold.slot(BarSlot.text("\n", null)).corner());
    }

    @Test
    public void theSamePagesAreKeptUntilTheRowChanges() {
        KeyboardLayout before = KeyboardLayouts.of(KeyboardLayoutId.EN_QWERTY, false, true);
        int revision = KeyboardLayouts.numberRowRevision();
        KeyboardLayouts.setNumberRowHolds(NumberRowHolds.parse("symbol", new String[10]));
        assertSame(before, KeyboardLayouts.of(KeyboardLayoutId.EN_QWERTY, false, true));
        assertEquals(revision, KeyboardLayouts.numberRowRevision());
        KeyboardLayouts.setNumberRowHolds(NumberRowHolds.parse("repeat", new String[10]));
        assertTrue(KeyboardLayouts.numberRowRevision() != revision);
        KeyboardLayouts.setNumberRowHolds(NumberRowHolds.DEFAULTS);
        assertEquals("!", row(KeyboardLayoutId.EN_QWERTY).get(0).longPressTexts().get(0));
    }

    private static List<SoftwareKeySpec> row(KeyboardLayoutId id) {
        return KeyboardLayouts.of(id, false, true).rows().get(0);
    }
}
