package com.retekey;

import static org.junit.Assert.assertFalse;

import org.junit.Test;

/** Per-orientation numbers-row preference defaults. */
public final class NumberRowSettingsTest {
    @Test
    public void defaultsToDisabled() {
        assertFalse(NumberRowSettings.DEFAULT_ENABLED);
    }
}
