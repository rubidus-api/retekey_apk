package com.retekey;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;

/** Android's clipboard, read and written in one place; a ROM that refuses is an empty clipboard. */
final class SystemClipboard {
    private SystemClipboard() {
    }

    /** What is on the clipboard, or null when there is nothing or it may not be read. */
    static ClipData read(Context context) {
        try {
            ClipboardManager manager = manager(context);
            if (manager == null || !manager.hasPrimaryClip()) {
                return null;
            }
            ClipData data = manager.getPrimaryClip();
            return data == null || data.getItemCount() == 0 ? null : data;
        } catch (RuntimeException refused) {
            return null;
        }
    }

    /** The first item as text, without ever opening another app's file ({@link ClipText}). */
    static CharSequence textOf(ClipData data) {
        if (data == null || data.getItemCount() == 0) {
            return null;
        }
        ClipData.Item item = data.getItemAt(0);
        return ClipText.of(item.getText(), item.getUri() == null ? null : item.getUri().toString());
    }

    /**
     * Puts text on the clipboard. False when the system would not take it: a very long text does
     * not fit through the call, and says so by throwing.
     */
    static boolean put(Context context, String label, CharSequence text) {
        try {
            ClipboardManager manager = manager(context);
            if (manager == null) {
                return false;
            }
            manager.setPrimaryClip(ClipData.newPlainText(label, text));
            return true;
        } catch (RuntimeException refused) {
            return false;
        }
    }

    private static ClipboardManager manager(Context context) {
        return Compat.systemService(context, Context.CLIPBOARD_SERVICE, ClipboardManager.class);
    }
}
