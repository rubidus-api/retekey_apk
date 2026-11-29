package com.retekey;

/**
 * The one panel that is open, and where it is (RFC-0015). Six separate flags used to each say part
 * of this, and every opener had to clear the others by hand.
 */
enum ActivePanel {
    NONE,
    /** The phonetic search or chart, above the keyboard. */
    IPA,
    HANJA_DOCKED,
    HANJA_FLOATING,
    /** The code-point pad in place of the keys: the keyboard's own frame stays. */
    UNICODE_DOCKED,
    UNICODE_FLOATING,
    CLIPBOARD,
    NOTEPAD;

    boolean isHanja() {
        return this == HANJA_DOCKED || this == HANJA_FLOATING;
    }

    boolean isUnicode() {
        return this == UNICODE_DOCKED || this == UNICODE_FLOATING;
    }

    boolean floats() {
        return this == HANJA_FLOATING || this == UNICODE_FLOATING;
    }

    /** Whether the input view is built around this panel instead of around the keyboard alone. */
    boolean ownsWindow() {
        return this != NONE && this != UNICODE_DOCKED;
    }

    boolean needsRebuildTo(ActivePanel next) {
        return this != next && (ownsWindow() || next.ownsWindow());
    }
}
