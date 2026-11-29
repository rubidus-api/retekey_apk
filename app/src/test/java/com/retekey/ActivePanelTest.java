package com.retekey;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public final class ActivePanelTest {
    @Test
    public void onlyThePadInPlaceOfTheKeysNeedsNoFrameOfItsOwn() {
        for (ActivePanel panel : ActivePanel.values()) {
            boolean keyboardFrame = panel == ActivePanel.NONE || panel == ActivePanel.UNICODE_DOCKED;
            assertEquals(panel.name(), !keyboardFrame, panel.ownsWindow());
        }
    }

    @Test
    public void aMoveRebuildsWhenEitherEndOwnsTheWindow() {
        for (ActivePanel from : ActivePanel.values()) {
            for (ActivePanel to : ActivePanel.values()) {
                assertEquals(from + ">" + to,
                    from != to && (from.ownsWindow() || to.ownsWindow()),
                    from.needsRebuildTo(to));
            }
        }
    }

    @Test
    public void eachKindIsRecognisedInEitherPlace() {
        assertTrue(ActivePanel.HANJA_DOCKED.isHanja() && ActivePanel.HANJA_FLOATING.isHanja());
        assertTrue(ActivePanel.UNICODE_DOCKED.isUnicode() && ActivePanel.UNICODE_FLOATING.isUnicode());
        assertFalse(ActivePanel.IPA.isHanja() || ActivePanel.NONE.isUnicode());
    }

    @Test
    public void onlyTheFloatingPlacesFloat() {
        for (ActivePanel panel : ActivePanel.values()) {
            assertEquals(panel.name(),
                panel == ActivePanel.HANJA_FLOATING || panel == ActivePanel.UNICODE_FLOATING,
                panel.floats());
        }
    }
}
