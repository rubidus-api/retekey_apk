package com.retekey;

import com.retekey.core.ControlKey;
import com.retekey.core.ModifierLatches;

/**
 * Decides what holding a key down means: opening its hold/flick UI, locking a modifier, repeating
 * a character/navigation key, or doing nothing. Android-free so hold vs repeat rules stay testable.
 */
final class KeyHoldPolicy {
    enum Action { HOLD, REPEAT, NONE }

    private KeyHoldPolicy() {
    }

    /** Whether dragging off this key emits a flick character instead of retargeting. */
    static boolean showsFlickGuide(SoftwareKeySpec key) {
        if (key == null) {
            return false;
        }
        return key.hasFlicks()
            || KanaFlick.of(key) != null
            || key.stableKeyId().startsWith("touch.cheonjiin.");
    }

    /** Whether holding an enabled key fires key repeats when long-press UI does not claim it. */
    static boolean repeatsOnHold(SoftwareKeySpec key) {
        if (key == null) {
            return false;
        }
        return key.enabled()
            && !key.isControl()
            && !key.hasLongPress()
            && !key.hasLongPressControl()
            && !key.hasHoldAction()
            && !key.holdTaken()
            && !showsFlickGuide(key);
    }

    /**
     * Whether lifting off a flick guide without having moved types the key's own letter. The middle
     * of the guide is the key's hold; where the key holds nothing, the finger only rested on the
     * letter, and a letter that was pressed must not be lost (§15.84).
     */
    static boolean guideRestTypesTap(SoftwareKeySpec key) {
        return !key.hasLongPress();
    }

    /** What the middle of the flick guide shows: what lifting there types, or null for a space. */
    static String guideCentre(SoftwareKeySpec key) {
        if (key.hasLongPress()) {
            return key.longPressTexts().get(0);
        }
        return "touch.text.space".equals(key.stableKeyId()) ? null : key.label();
    }

    static Action actionFor(SoftwareKeySpec key, boolean repeatEnabled) {
        if (key == null || (!key.enabled() && !key.isControl())) {
            return Action.NONE;
        }
        if (key.hasLongPress()
                || key.hasLongPressControl()
                || key.hasHoldAction()
                || showsFlickGuide(key)
                || (key.isControl()
                    && (key.control() == ControlKey.SHIFT
                        || ModifierLatches.handles(key.control())))) {
            return Action.HOLD;
        }
        if (repeatEnabled && repeatsOnHold(key)) {
            return Action.REPEAT;
        }
        return Action.NONE;
    }
}
