package com.retekey;

/**
 * Whether a row of digits (1–0) sits above the letter keys — stored per screen orientation, since
 * a portrait screen often has room for a fifth row while a short landscape screen may not.
 *
 * <p>Off by default so existing keyboards keep their layout until the user turns it on.
 * Android-free so preference-key recognition and defaults can be unit-tested directly.
 */
final class NumberRowSettings {
    static final String PREF_KEY = "number_row";
    static final boolean DEFAULT_ENABLED = false;

    private NumberRowSettings() {
    }

    /** Whether a changed preference key is this setting, either un-oriented or per orientation. */
    static boolean isKey(String changed) {
        return PREF_KEY.equals(changed)
            || (changed != null && changed.startsWith(PREF_KEY + "."));
    }
}
