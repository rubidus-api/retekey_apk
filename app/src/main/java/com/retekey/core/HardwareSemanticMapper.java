package com.retekey.core;

@FunctionalInterface
public interface HardwareSemanticMapper {
    HardwareSemanticMapper NONE = (stableKeyId, shift) -> null;

    SemanticInput map(String stableKeyId, boolean shift);

    default SemanticInput map(String stableKeyId, boolean shift, boolean capsLock) {
        return map(stableKeyId, shift);
    }

    /**
     * The same with AltGr held, for a layout that has that layer. Asked only when
     * {@link #hasAltGr} says so; null means the layer has nothing on the key.
     */
    default SemanticInput mapAltGr(String stableKeyId, boolean shift, boolean capsLock) {
        return null;
    }

    /** Whether the right Alt is AltGr here: a third and fourth character on each key. */
    default boolean hasAltGr() {
        return false;
    }

    /** Whether the layout has a place for this key at all, on any layer. */
    default boolean claims(String stableKeyId) {
        return false;
    }

    static HardwareSemanticMapper none() {
        return NONE;
    }
}
