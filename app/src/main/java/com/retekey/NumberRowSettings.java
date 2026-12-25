package com.retekey;

/**
 * Whether the keyboard has a row of digits (1–0) as its first row: four rows become five inside the
 * same height, unlike the action bar, which is a strip of its own. Stored per screen orientation, since
 * a portrait screen often has room for a fifth row while a short landscape screen may not.
 *
 * <p>Off by default so existing keyboards keep their layout until the user turns it on.
 * Android-free so preference constants and defaults can be unit-tested directly.
 */
final class NumberRowSettings {
    static final String PREF_KEY = "number_row";
    static final boolean DEFAULT_ENABLED = false;

    /** What holding a number does, for the row: one setting for both ways of holding the screen. */
    static final String KEY_HOLD = "number_row_hold";

    /** One number's own hold, {@code index} counting along the row (1–9, 0); absent, the row's. */
    static String holdKey(int index) {
        return KEY_HOLD + "." + "1234567890".charAt(index);
    }

    private NumberRowSettings() {
    }
}
