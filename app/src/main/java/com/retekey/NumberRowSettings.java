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

    private NumberRowSettings() {
    }
}
