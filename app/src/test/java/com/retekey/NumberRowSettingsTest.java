package com.retekey;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Per-orientation numbers-row preference defaults and key recognition. */
public final class NumberRowSettingsTest {
    @Test
    public void defaultsToDisabled() {
        assertFalse(NumberRowSettings.DEFAULT_ENABLED);
    }

    @Test
    public void recognisesItsPreferenceKeys() {
        assertTrue(NumberRowSettings.isKey(NumberRowSettings.PREF_KEY));
        assertTrue(NumberRowSettings.isKey(
            ScreenOrientation.PORTRAIT.key(NumberRowSettings.PREF_KEY)));
        assertTrue(NumberRowSettings.isKey(
            ScreenOrientation.LANDSCAPE.key(NumberRowSettings.PREF_KEY)));
        assertFalse(NumberRowSettings.isKey(null));
        assertFalse(NumberRowSettings.isKey(ActionBarPosition.PREF_KEY));
        assertFalse(NumberRowSettings.isKey(
            ScreenOrientation.PORTRAIT.key(KeyGapSettings.KEY_CELL_PERCENT)));
    }
}
