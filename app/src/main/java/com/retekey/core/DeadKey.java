package com.retekey.core;

import java.util.HashMap;
import java.util.Map;

/**
 * A key that types nothing by itself and changes the letter after it: ´ then e is é (RFC-0011 G2-b).
 * The pairs are the ones each Windows layout defines (kbdlayout.info, read exactly), so a layout's
 * dead key makes here what its caps promise and nothing else.
 *
 * <p>A dead key travels from the physical-key table to {@link DeadKeyComposer} as text, like every
 * other key: {@link #marker()}, a private-use pair no keyboard types. {@link #plain} turns one back
 * into the accent it stands for, so a marker never reaches an editor.
 */
public enum DeadKey {
    CIRCUMFLEX("^", "aâeêiîoôuûAÂEÊIÎOÔUÛıîİÎ"),
    DIAERESIS("¨", "aäeëiïoöuüyÿAÄEËIÏOÖUÜ"),
    GRAVE("`", "aàeèiìoòuùAÀEÈIÌOÒUÙ"),
    ACUTE("´", "aáeéiíoóuúyýAÁEÉIÍOÓUÚYÝ"),
    TILDE("~", "aãoõnñAÃOÕNÑ"),
    /** Polish Programmers' tilde, which is how that layout types its letters without AltGr. */
    POLISH("~", "eęoóaąsślłzżxźcćnńEĘOÓAĄSŚLŁZŻXŹCĆNŃ"),
    TONOS("΄", "αάεέιίοόυύωώηήΑΆΕΈΙΊΟΌΥΎΩΏΗΉ"),
    DIALYTIKA("¨", "ιϊυϋΙΪΥΫ"),
    DIALYTIKA_TONOS("΅", "ιΐυΰ"),
    // Russian Mnemonic: a letter of its own that waits to see whether it is half of another.
    RU_YERU("ы", "аяеэуюоё"),
    RU_YERU_CAPITAL("Ы", "аЯеЭуЮоЁАЯЕЭУЮОЁ"),
    RU_ES("с", "цщхш"),
    RU_ES_CAPITAL("С", "цЩхШЦЩХШ"),
    RU_SHORT_I("й", "аяеэуюоё"),
    RU_SHORT_I_CAPITAL("Й", "аЯеЭуЮоЁАЯЕЭУЮОЁ"),
    RU_TSE("ц", "хч"),
    RU_TSE_CAPITAL("Ц", "хЧХЧ");

    private static final char MARK = '\uF8F0';

    private final String spacing;
    private final Map<String, String> pairs = new HashMap<>();

    /** @param pairs each base letter followed by what it becomes; every one is a single char. */
    DeadKey(String spacing, String pairs) {
        this.spacing = spacing;
        for (int i = 0; i < pairs.length(); i += 2) {
            this.pairs.put(pairs.substring(i, i + 1), pairs.substring(i + 1, i + 2));
        }
    }

    /** What the key types when nothing joins it. */
    public String spacing() {
        return spacing;
    }

    /** What this key makes of {@code base}, or null when the layout has no such pair. */
    public String joined(String base) {
        return pairs.get(base);
    }

    /** Whether the key is a letter waiting to be more, rather than an accent waiting for a letter. */
    public boolean isLetter() {
        return Character.isLetter(spacing.charAt(0));
    }

    public String marker() {
        return new String(new char[] {MARK, (char) ('A' + ordinal())});
    }

    /** The dead key {@code text} is the marker of, or null for ordinary text. */
    public static DeadKey of(String text) {
        if (text == null || text.length() != 2 || text.charAt(0) != MARK) {
            return null;
        }
        int index = text.charAt(1) - 'A';
        return index >= 0 && index < values().length ? values()[index] : null;
    }

    /** {@code text} itself, or the accent when it is a dead key's marker. */
    public static String plain(String text) {
        DeadKey dead = of(text);
        return dead == null ? text : dead.spacing;
    }
}
