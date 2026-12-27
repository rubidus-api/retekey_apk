package com.retekey;

import com.retekey.core.DeadKey;
import com.retekey.core.HardwareSemanticMapper;
import com.retekey.core.SemanticInput;
import java.util.HashMap;
import java.util.Map;

/**
 * BÉPO 1.1, the French layout of NF Z71-300, on a physical keyboard: four characters on each key,
 * the last two with AltGr. The table is xkeyboard-config's {@code fr(bepo_afnor)}, by US position.
 * Its Caps Lock follows that file too: the digit row's digits are on Shift, and Caps Lock gives
 * them. On a keyboard without the key beside the left Shift, ê is ^ then e.
 */
final class BepoHardwareLayout implements HardwareSemanticMapper {
    static final BepoHardwareLayout MAPPER = new BepoHardwareLayout();

    /** What Caps Lock turns over: nothing, the first two characters, or the AltGr two as well. */
    private enum Caps { NONE, BASE, BOTH }

    private static final class Key {
        final Caps caps;
        final String[] levels;

        Key(Caps caps, String[] levels) {
            this.caps = caps;
            this.levels = levels;
        }
    }

    private final Map<String, Key> keys = new HashMap<>();

    private BepoHardwareLayout() {
        key("keycode.68", Caps.NONE, "$", "#", "–", "¶");
        key("keycode.8", Caps.BASE, "\"", "1", "—", "„");
        key("keycode.9", Caps.BASE, "«", "2", "<", "“");
        key("keycode.10", Caps.BASE, "»", "3", ">", "”");
        key("keycode.11", Caps.BASE, "(", "4", "[", "⩽");
        key("keycode.12", Caps.BASE, ")", "5", "]", "⩾");
        key("keycode.13", Caps.BASE, "@", "6", "^", "\u262D");
        key("keycode.14", Caps.BASE, "+", "7", "±", "¬");
        key("keycode.15", Caps.BASE, "-", "8", "−", "¼");
        key("keycode.16", Caps.BASE, "/", "9", "÷", "½");
        key("keycode.7", Caps.BASE, "*", "0", "×", "¾");
        key("keycode.69", Caps.NONE, "=", "°", "≠", "′");
        key("keycode.70", Caps.NONE, "%", "`", "‰", "″");
        key("key.q", Caps.BASE, "b", "B", "|", "_");
        key("key.w", Caps.BASE, "é", "É", DeadKey.BEPO_ACUTE.marker(), "\u2665");
        key("key.e", Caps.BASE, "p", "P", "&", "§");
        key("key.r", Caps.BOTH, "o", "O", "œ", "Œ");
        key("key.t", Caps.BASE, "è", "È", DeadKey.BEPO_GRAVE.marker(), "`");
        key("key.y", Caps.NONE, DeadKey.BEPO_CIRCUMFLEX.marker(), "!", "¡", "\u2620");
        key("key.u", Caps.BASE, "v", "V", DeadKey.BEPO_CARON.marker(), "\u2622");
        key("key.i", Caps.BASE, "d", "D", DeadKey.BEPO_SCIENCE.marker(), "\u2623");
        key("key.o", Caps.BASE, "l", "L", DeadKey.BEPO_STROKE.marker(), "£");
        key("key.p", Caps.BASE, "j", "J", "\u262E", "\u262F");
        key("keycode.71", Caps.BASE, "z", "Z", DeadKey.BEPO_BAR.marker(), "\u2619");
        key("keycode.72", Caps.BASE, "w", "W", "\u269C", "\u267F");
        key("key.a", Caps.BOTH, "a", "A", "æ", "Æ");
        key("key.s", Caps.BOTH, "u", "U", "ù", "Ù");
        key("key.d", Caps.BASE, "i", "I", DeadKey.BEPO_DIAERESIS.marker(),
            DeadKey.BEPO_ABOVE_DOT.marker());
        key("key.f", Caps.BASE, "e", "E", "€", DeadKey.BEPO_CURRENCY.marker());
        key("key.g", Caps.NONE, ",", ";", "'", DeadKey.BEPO_COMMA_BELOW.marker());
        key("key.h", Caps.BASE, "c", "C", DeadKey.BEPO_CEDILLA.marker(), "©");
        key("key.j", Caps.BASE, "t", "T", DeadKey.BEPO_SUPERSCRIPT.marker(), "™");
        key("key.k", Caps.BASE, "s", "S", DeadKey.BEPO_LATIN.marker(), "ſ");
        key("key.l", Caps.BASE, "r", "R", DeadKey.BEPO_BREVE.marker(), "®");
        key("keycode.74", Caps.BASE, "n", "N", DeadKey.BEPO_TILDE.marker(), "\u2693");
        key("keycode.75", Caps.BASE, "m", "M", DeadKey.BEPO_MACRON.marker(), "\u26FD");
        key("keycode.73", Caps.BASE, "ç", "Ç", "\u2708", "\uD83C\uDD2F");
        key("iso102", Caps.BASE, "ê", "Ê", "/", "^");
        key("key.z", Caps.BASE, "à", "À", "\\", "‚");
        key("key.x", Caps.BASE, "y", "Y", "{", "‘");
        key("key.c", Caps.BASE, "x", "X", "}", "’");
        key("key.v", Caps.NONE, ".", ":", "…", "·");
        key("key.b", Caps.BASE, "k", "K", "~", "\u2011");
        key("key.n", Caps.NONE, "’", "?", "¿", DeadKey.BEPO_HOOK.marker());
        key("key.m", Caps.BASE, "q", "Q", DeadKey.BEPO_RING.marker(), DeadKey.BEPO_HORN.marker());
        key("keycode.55", Caps.BASE, "g", "G", DeadKey.BEPO_GREEK.marker(), "†");
        key("keycode.56", Caps.BASE, "h", "H", DeadKey.BEPO_BELOW_DOT.marker(), "‡");
        key("keycode.76", Caps.BASE, "f", "F", DeadKey.BEPO_OGONEK.marker(), "\u26C4");
        key("keycode.62", Caps.NONE, null, "\u202F", "_", "\u00A0");
    }

    private void key(String position, Caps caps, String... levels) {
        keys.put("hardware." + position, new Key(caps, levels));
    }

    @Override
    public SemanticInput map(String stableKeyId, boolean shift) {
        return map(stableKeyId, shift, false);
    }

    @Override
    public SemanticInput map(String stableKeyId, boolean shift, boolean capsLock) {
        Key key = keys.get(stableKeyId);
        return key == null ? null : level(key, 0, shift ^ (capsLock && key.caps != Caps.NONE));
    }

    @Override
    public SemanticInput mapAltGr(String stableKeyId, boolean shift, boolean capsLock) {
        Key key = keys.get(stableKeyId);
        return key == null ? null : level(key, 2, shift ^ (capsLock && key.caps == Caps.BOTH));
    }

    @Override
    public boolean hasAltGr() {
        return true;
    }

    @Override
    public boolean claims(String stableKeyId) {
        return keys.containsKey(stableKeyId);
    }

    private static SemanticInput level(Key key, int first, boolean second) {
        String text = key.levels[first + (second ? 1 : 0)];
        return text == null ? null : SemanticInput.text(text);
    }
}
