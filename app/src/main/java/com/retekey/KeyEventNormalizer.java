package com.retekey;

import android.view.KeyEvent;
import com.retekey.core.HardwareEventNormalizer;
import com.retekey.core.HardwareSemanticMapper;
import com.retekey.core.InputAction;
import com.retekey.core.ProjectKeyEvent;
import com.retekey.core.RawHardwareKeyEvent;
import com.retekey.core.SemanticInput;

public final class KeyEventNormalizer {
    /**
     * The key an ISO keyboard has between the left Shift and Z. Android gives it the backslash's
     * key code, so only the scan code tells the two apart.
     */
    static final String ISO_102 = "hardware.iso102";
    private static final int SCAN_102ND = 86;

    private KeyEventNormalizer() {
    }

    public static ProjectKeyEvent fromAndroid(int keyCode, KeyEvent event) {
        return fromAndroid(keyCode, event, HardwareSemanticMapper.none());
    }

    public static ProjectKeyEvent fromAndroid(
        int keyCode,
        KeyEvent event,
        HardwareSemanticMapper mapper
    ) {
        if (event == null || mapper == null) {
            throw new IllegalArgumentException("event and mapper are required");
        }

        InputAction action = actionFromAndroid(event.getAction());
        int rawMetaState = event.getMetaState();
        String stableKeyId = stableKeyId(keyCode, event, mapper);
        boolean altGr = isAltGr(event, mapper);
        SemanticInput mappedInput = keyCode == KeyEvent.KEYCODE_DEL
            ? SemanticInput.deleteBackward()
            : altGr ? mapper.mapAltGr(stableKeyId, event.isShiftPressed(), event.isCapsLockOn())
            : mapper.map(stableKeyId, event.isShiftPressed(), event.isCapsLockOn());

        RawHardwareKeyEvent raw = RawHardwareKeyEvent.builder(action, keyCode)
            .stableKeyId(stableKeyId)
            .scanCode(event.getScanCode())
            .deviceId(event.getDeviceId())
            .deviceSource(event.getSource())
            .unicodeValue(event.getUnicodeChar())
            .characters(multipleCharacters(event, action))
            .shift(event.isShiftPressed())
            .ctrl(event.isCtrlPressed())
            // AltGr chose the character; it is not a chord with Alt.
            .alt(event.isAltPressed() && !(altGr && mapper.claims(stableKeyId)))
            .meta(event.isMetaPressed())
            .capsLock(event.isCapsLockOn())
            .function(event.isFunctionPressed())
            .sym((rawMetaState & KeyEvent.META_SYM_ON) != 0)
            .rawMetaState(rawMetaState)
            .repeatCount(event.getRepeatCount())
            .canceled(event.isCanceled())
            .mappedInput(mappedInput)
            .build();
        return HardwareEventNormalizer.normalize(raw);
    }

    @SuppressWarnings("deprecation")
    private static InputAction actionFromAndroid(int action) {
        switch (action) {
            case KeyEvent.ACTION_DOWN:
                return InputAction.DOWN;
            case KeyEvent.ACTION_UP:
                return InputAction.UP;
            case KeyEvent.ACTION_MULTIPLE:
                return InputAction.MULTIPLE;
            default:
                return InputAction.UNKNOWN;
        }
    }

    @SuppressWarnings("deprecation")
    private static String multipleCharacters(KeyEvent event, InputAction action) {
        if (action != InputAction.MULTIPLE) {
            return "";
        }
        String characters = event.getCharacters();
        return characters == null ? "" : characters;
    }

    /** Whether this event is typed on the AltGr layer: the right Alt alone, in a layout with one. */
    static boolean isAltGr(KeyEvent event, HardwareSemanticMapper mapper) {
        int meta = event.getMetaState();
        return mapper.hasAltGr()
            && (meta & KeyEvent.META_ALT_RIGHT_ON) != 0
            && (meta & KeyEvent.META_ALT_LEFT_ON) == 0
            && !event.isCtrlPressed()
            && !event.isMetaPressed();
    }

    static String stableKeyId(int keyCode, KeyEvent event, HardwareSemanticMapper mapper) {
        return event.getScanCode() == SCAN_102ND && mapper.claims(ISO_102)
            ? ISO_102 : stableKeyId(keyCode);
    }

    private static String stableKeyId(int keyCode) {
        if (keyCode == KeyEvent.KEYCODE_DEL) {
            return "hardware.edit.backspace";
        }
        if (keyCode >= KeyEvent.KEYCODE_A && keyCode <= KeyEvent.KEYCODE_Z) {
            char letter = (char) ('a' + keyCode - KeyEvent.KEYCODE_A);
            return "hardware.key." + letter;
        }
        return "hardware.keycode." + keyCode;
    }
}
