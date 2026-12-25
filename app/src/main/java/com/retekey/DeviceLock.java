package com.retekey;

import android.app.KeyguardManager;
import android.content.Context;
import android.os.Build;

/**
 * Whether the device is locked behind something only its owner can open.
 *
 * <p>The keyboard also comes up on the lock screen, for the password and for a reply from a
 * notification. Notes and kept clips are the owner's, so they wait for the unlock (RFC-0018 H3).
 */
final class DeviceLock {
    private DeviceLock() {
    }

    static boolean isLocked(Context context) {
        try {
            KeyguardManager keyguard = Compat.systemService(
                context, Context.KEYGUARD_SERVICE, KeyguardManager.class);
            if (keyguard == null) {
                return false;
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP_MR1) {
                return keyguard.isDeviceLocked();
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN) {
                return keyguard.isKeyguardLocked() && keyguard.isKeyguardSecure();
            }
            return keyguard.inKeyguardRestrictedInputMode();
        } catch (RuntimeException unanswered) {
            return false;
        }
    }
}
