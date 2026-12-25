package com.retekey;

import java.util.Locale;

/**
 * What a clipboard item is read as: its own text, or the address it holds.
 *
 * <p>The platform's {@code coerceToText} opens a {@code content:} address and reads the whole
 * stream on the calling thread. The keyboard looks at the clipboard whenever it changes, so
 * another app's slow or endless file would have stopped the keyboard or used up its memory
 * (RFC-0018 M1). A file is not text to type; it is left alone.
 */
final class ClipText {
    private static final String[] FILES = {"content:", "file:", "android.resource:"};

    private ClipText() {
    }

    /** The text for an item with this text and this address, either of which may be missing. */
    static CharSequence of(CharSequence text, String uri) {
        if (text != null && text.length() > 0) {
            return text;
        }
        if (uri == null || uri.isEmpty()) {
            return null;
        }
        String lower = uri.toLowerCase(Locale.ROOT);
        for (String scheme : FILES) {
            if (lower.startsWith(scheme)) {
                return null;
            }
        }
        return uri;
    }
}
