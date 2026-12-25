package com.retekey;

import android.view.KeyEvent;
import org.junit.Assert;
import org.junit.Test;

/** RFC-0018 M2: an open note must not swallow the phone's own keys. */
public final class DeviceKeysTest {
    @Test
    public void thePhonesOwnKeysAreNotTyping() {
        int[] own = {KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_HOME, KeyEvent.KEYCODE_MENU,
            KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent.KEYCODE_VOLUME_MUTE,
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_HEADSETHOOK,
            KeyEvent.KEYCODE_CAMERA, KeyEvent.KEYCODE_POWER, KeyEvent.KEYCODE_BRIGHTNESS_UP};
        for (int key : own) {
            Assert.assertTrue("key " + key, DeviceKeys.isDeviceKey(key));
        }
    }

    @Test
    public void typingKeysAreNotThePhones() {
        int[] typing = {KeyEvent.KEYCODE_A, KeyEvent.KEYCODE_1, KeyEvent.KEYCODE_SPACE,
            KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_DEL, KeyEvent.KEYCODE_ESCAPE,
            KeyEvent.KEYCODE_TAB, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_F1};
        for (int key : typing) {
            Assert.assertFalse("key " + key, DeviceKeys.isDeviceKey(key));
        }
    }
}
