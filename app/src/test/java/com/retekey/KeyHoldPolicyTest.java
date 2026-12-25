package com.retekey;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import com.retekey.core.SemanticInput;

/** Hold vs auto-repeat classification for {@link KeyHoldPolicy}. */
public final class KeyHoldPolicyTest {

    @Test
    public void flickOnlyKeyHoldsAndDoesNotAutoRepeat() {
        SoftwareKeySpec customFlickOnly = SoftwareKeySpec.enabled(
                "touch.test.flick", "x", SemanticInput.text("x"))
            .withFlicks("L", null, null, null);
        assertTrue(KeyHoldPolicy.showsFlickGuide(customFlickOnly));
        assertFalse(KeyHoldPolicy.repeatsOnHold(customFlickOnly));
        assertEquals(KeyHoldPolicy.Action.HOLD, KeyHoldPolicy.actionFor(customFlickOnly, true));

        SoftwareKeySpec kana = KeyboardLayouts.of(KeyboardLayoutId.JA_FLICK, false)
            .findById("touch.kana.ka");
        assertTrue(KeyHoldPolicy.showsFlickGuide(kana));
        assertFalse(KeyHoldPolicy.repeatsOnHold(kana));
        assertEquals(KeyHoldPolicy.Action.HOLD, KeyHoldPolicy.actionFor(kana, true));
    }

    @Test
    public void plainTypingKeyRepeatsOnlyWhenEnabled() {
        SoftwareKeySpec plain = SoftwareKeySpec.enabled(
            "touch.test.plain", "a", SemanticInput.text("a"));
        assertTrue(KeyHoldPolicy.repeatsOnHold(plain));
        assertEquals(KeyHoldPolicy.Action.REPEAT, KeyHoldPolicy.actionFor(plain, true));
        assertEquals(KeyHoldPolicy.Action.NONE, KeyHoldPolicy.actionFor(plain, false));
    }

    @Test
    public void disabledNonControlKeyDoesNothing() {
        SoftwareKeySpec disabled = SoftwareKeySpec.disabled("touch.test.disabled", " ");
        assertFalse(KeyHoldPolicy.repeatsOnHold(disabled));
        assertEquals(KeyHoldPolicy.Action.NONE, KeyHoldPolicy.actionFor(disabled, true));
    }

    @Test
    public void aLetterWhoseDigitTheNumbersRowTookDoesNotRepeat() {
        int taken = 0;
        for (KeyboardLayoutId id : KeyboardLayoutId.values()) {
            if (!KeyboardLayouts.supportsNumberRow(id)) {
                continue;
            }
            for (boolean shifted : new boolean[] {false, true}) {
                KeyboardLayout without = KeyboardLayouts.of(id, shifted);
                KeyboardLayout with = KeyboardLayouts.of(id, shifted, true);
                for (int r = 0; r < without.rows().size(); r++) {
                    for (int k = 0; k < without.rows().get(r).size(); k++) {
                        SoftwareKeySpec before = without.rows().get(r).get(k);
                        SoftwareKeySpec after = with.rows().get(r + 1).get(k);
                        // The row takes a digit away; it must not turn the hold into a repeat.
                        assertEquals(id + " shifted=" + shifted + " " + after.label(),
                            KeyHoldPolicy.repeatsOnHold(before), KeyHoldPolicy.repeatsOnHold(after));
                        if (before.hasLongPress() && !after.hasLongPress()) {
                            taken++;
                        }
                    }
                }
            }
        }
        assertTrue("the numbers row takes digits somewhere", taken > 0);
        SoftwareKeySpec q = KeyboardLayouts.of(KeyboardLayoutId.EN_QWERTY, false, true)
            .findById("touch.en.q");
        assertEquals(KeyHoldPolicy.Action.NONE, KeyHoldPolicy.actionFor(q, true));
        assertFalse("a wider copy is the same key", KeyHoldPolicy.repeatsOnHold(q.withColumnSpan(2)));
    }

    @Test
    public void theDigitsHoldTheirSymbolsInsteadOfRepeating() {
        java.util.List<SoftwareKeySpec> digits =
            KeyboardLayouts.of(KeyboardLayoutId.KO_DUBEOLSIK, false, true).rows().get(0);
        String symbols = "!@#$%^&*()";
        for (int i = 0; i < digits.size(); i++) {
            assertEquals(java.util.Collections.singletonList(symbols.substring(i, i + 1)),
                digits.get(i).longPressTexts());
            assertEquals(KeyHoldPolicy.Action.HOLD, KeyHoldPolicy.actionFor(digits.get(i), true));
        }
    }

    @Test
    public void restingOnAFlickLetterWithNoHoldTypesTheLetter() {
        SoftwareKeySpec held = KeyboardLayouts.of(KeyboardLayoutId.ES_QWERTY, false)
            .findById("touch.en.e");
        assertFalse(KeyHoldPolicy.guideRestTypesTap(held));
        assertEquals("3", KeyHoldPolicy.guideCentre(held));
        // The numbers row took the 3, so the guide's middle is the letter itself.
        SoftwareKeySpec taken = KeyboardLayouts.of(KeyboardLayoutId.ES_QWERTY, false, true)
            .findById("touch.en.e");
        assertTrue(taken.hasFlicks());
        assertTrue(KeyHoldPolicy.guideRestTypesTap(taken));
        assertEquals("e", KeyHoldPolicy.guideCentre(taken));
        // Thai letters never had a hold there, with or without the row.
        SoftwareKeySpec thai = KeyboardLayouts.of(KeyboardLayoutId.TH_KEDMANEE, false)
            .findById("touch.en.ก");
        assertTrue(thai.hasFlicks());
        assertTrue(KeyHoldPolicy.guideRestTypesTap(thai));
        // Persian space flicks a joiner; its middle stays blank and types the space.
        SoftwareKeySpec space = KeyboardLayouts.of(KeyboardLayoutId.FA_ISIRI, false)
            .findById("touch.text.space");
        assertTrue(space.hasFlicks());
        assertEquals(null, KeyHoldPolicy.guideCentre(space));
    }
}
