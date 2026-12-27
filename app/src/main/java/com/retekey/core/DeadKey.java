package com.retekey.core;

import java.text.Normalizer;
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
    RU_TSE_CAPITAL("Ц", "хЧХЧ"),
    // BÉPO 1.1 (NF Z71-300). An accent there goes on every letter Unicode has it for, so the pairs
    // come from normalisation; only what is not an accent on a letter is written out. The key
    // pressed twice is another accent, and different accents stack (^ then ´ then e is ế).
    BEPO_CIRCUMFLEX("^", 0x302, "0⁰1¹2²3³4⁴5⁵6⁶7⁷8⁸9⁹+⁺-⁻=⁼(⁽)⁾"),
    BEPO_CIRCUMFLEX_BELOW("^^", 0x32D, ""),
    BEPO_ACUTE("´", 0x301, ""),
    BEPO_DOUBLE_ACUTE("˝", 0x30B, ""),
    BEPO_GRAVE("`", 0x300, ""),
    BEPO_DOUBLE_GRAVE("``", 0x30F, ""),
    BEPO_CARON("ˇ", 0x30C, "0₀1₁2₂3₃4₄5₅6₆7₇8₈9₉+₊-₋=₌(₍)₎"),
    BEPO_DIAERESIS("¨", 0x308, ""),
    BEPO_DIAERESIS_BELOW("¨¨", 0x324, ""),
    BEPO_ABOVE_DOT("˙", 0x307, "iıjȷLĿlŀ"),
    BEPO_BELOW_DOT(".", 0x323, ""),
    BEPO_BREVE("˘", 0x306, ""),
    BEPO_INVERTED_BREVE("˘˘", 0x311, "HḪhḫ"),
    BEPO_TILDE("~", 0x303, "-≃>≳<≲"),
    BEPO_TILDE_BELOW("~~", 0x330, "LⱢlɫ"),
    BEPO_MACRON("¯", 0x304, ""),
    BEPO_MACRON_BELOW("_", 0x331, ""),
    BEPO_RING("°", 0x30A, ""),
    BEPO_RING_BELOW("°°", 0x325, ""),
    BEPO_CEDILLA("¸", 0x327, ""),
    BEPO_COMMA_BELOW(",", 0x326, ""),
    BEPO_OGONEK("˛", 0x328, ""),
    // On a consonant the hook is the letter's own; where Unicode has two, the second is on twice.
    BEPO_HOOK("\u0309", 0x309, "BƁbɓCƇcƈDƉdɖFƑfƒGƓgɠHꜦhꜧKƘkƙMⱮmɱNƝnɲPƤpƥQɊqɋRⱤrɽsʂTƮtʈVƲvʋZȤzȥ"),
    BEPO_HOOK_TWICE("\u0309\u0309", 0, "BƁbɓCƇcƈDƊdɗGƓgɠHꞪhɦKƘkƙPƤpƥTƬtƭVƲvʋWⱲwⱳYƳyƴ"),
    BEPO_HORN("\u031B", 0x31B, ""),
    BEPO_STROKE("/", 0x338, "AȺaⱥCȻcȼEɆeɇGꞠgꞡKꞢkꞣLŁlłNꞤnꞥOØoøQꝘqꝙRꞦrꞧSꞨsꞩTȾtⱦVꝞvꝟ"),
    BEPO_BAR("–", 0, "2ƻBɃbƀCꞒcꞓDĐdđFꞘfꞙGǤgǥHĦhħIƗiɨJɈjɉKꝀkꝁLȽlƚ"
        + "OꝊoꝋPⱣpᵽQꝖqꝗRɌrɍTŦtŧUɄuʉYɎyɏZƵzƶ"),
    BEPO_SUPERSCRIPT("ᵉ", 0, "0⁰1¹2²3³4⁴5⁵6⁶7⁷8⁸9⁹+⁺-⁻=⁼(⁽)⁾AᴬÆᴭBᴮDᴰEᴱGᴳHᴴIᴵJᴶKᴷLᴸMᴹNᴺOᴼPᴾRᴿ"
        + "TᵀUᵁVⱽWᵂaᵃbᵇcᶜdᵈeᵉfᶠgᵍhʰiⁱjʲkᵏlˡmᵐnⁿoᵒœꟹpᵖrʳsˢtᵗuᵘvᵛwʷxˣyʸzᶻ"),
    BEPO_SUBSCRIPT("ₑ", 0, "0₀1₁2₂3₃4₄5₅6₆7₇8₈9₉+₊-₋=₌(₍)₎aₐeₑhₕiᵢjⱼkₖlₗmₘnₙoₒpₚrᵣsₛtₜuᵤvᵥxₓ"),
    BEPO_GREEK("µ", 0, "AΑaαBΒbβCΨcψDΔdδEΕeεFΦfφGΓgγHΗhηIΙiιJΞjξKΚkκLΛlλMΜmμNΝnνOΟoοPΠpπ"
        + "QΧqχRΡrρSΣsσTΤtτUΘuθVΩvωWςwςXΧxχYΥyυZΖzζ"),
    BEPO_CURRENCY("¤", 0, "A₳a؋B฿b₿C₡c¢D₯d₫e₠F₣fƒg₳h₴I៛i﷼k₭L₤l₺Mℳm₥n₦O૱o௹P₧p₱R₹r₽S₷s₪T₮t₸U圓u元w₩Y円y¥"),
    /** Letters French has no key for. The common ones only, not the driver's whole page. */
    BEPO_LATIN("ß", 0, "sßSẞnŋNŊdðDÐtþTÞjĳJĲzʒZƷeəEƏoɔOƆéɛÉƐaɑmºfª«‹»›"
        + "èǝÈƎgɣGƔiɩIƖuʊUƱvʌVɅyȝYȜçʃÇƩkĸ−‐–‒#♯$♭!‽?⸮¼⅓¾⅔"),
    /** Mathematics: again the common ones only. */
    BEPO_SCIENCE("∞", 0, "a∀e∈E∃O∅o∘u∪U∩s∫S∑P∏v∨V√d∂D∆t⊥T⊤C∁NℵlℓhℎW∿w≈(⌊)⌋@⟶=↔°⇔8∝-∞.∙<≺>≻"
        + "≠≡⩽≤⩾≥+⊕*⊗é∧è←È⇐^→!⇒j↑J↓€⊂'⊃2≪3≫|∣\\∖");

    private static final char MARK = '\uF8F0';

    private final String spacing;
    /** The combining mark this key puts on a letter, or 0 when its pairs are all it makes. */
    private final int mark;
    private final Map<String, String> pairs = new HashMap<>();

    /** @param pairs each base letter followed by what it becomes; every one is a single char. */
    DeadKey(String spacing, String pairs) {
        this(spacing, 0, pairs);
    }

    DeadKey(String spacing, int mark, String pairs) {
        this.spacing = spacing;
        this.mark = mark;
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
        String pair = pairs.get(base);
        if (pair == null && mark != 0) {
            pair = marked(base);
        }
        return pair != null ? pair : underItsAccents(base);
    }

    /** A pair for the bare letter, its accents put back: ó and / is ǿ, as ø and ´ is. */
    private String underItsAccents(String base) {
        String parts = Normalizer.normalize(base, Normalizer.Form.NFD);
        if (parts.equals(base) || parts.isEmpty()) {
            return null;
        }
        int letter = Character.charCount(parts.codePointAt(0));
        String pair = pairs.get(parts.substring(0, letter));
        if (pair == null) {
            return null;
        }
        String one = Normalizer.normalize(pair + parts.substring(letter), Normalizer.Form.NFC);
        return one.codePointCount(0, one.length()) == 1 ? one : null;
    }

    /**
     * {@code base} with this key's mark, when Unicode has the two as one character. The mark is
     * tried at every place among those the letter already carries: ê and ´ is ế, but Ṡ and ´ is Ṥ
     * only with the acute under the dot. On v the four tones of pinyin's ü.
     */
    private String marked(String base) {
        boolean tone = mark == 0x300 || mark == 0x301 || mark == 0x304 || mark == 0x30C;
        String letter = tone && base.equals("v") ? "ü" : tone && base.equals("V") ? "Ü" : base;
        String parts = Normalizer.normalize(letter, Normalizer.Form.NFD);
        if (parts.isEmpty() || parts.codePointCount(0, parts.length()) > 4) {
            return null;
        }
        for (int at = parts.length(); at >= Character.charCount(parts.codePointAt(0)); at--) {
            String one = Normalizer.normalize(
                parts.substring(0, at) + (char) mark + parts.substring(at), Normalizer.Form.NFC);
            if (one.codePointCount(0, one.length()) == 1) {
                return one;
            }
        }
        return null;
    }

    /** Whether another dead key may follow this one and both go on the next letter (BÉPO). */
    boolean stacks() {
        return ordinal() >= BEPO_CIRCUMFLEX.ordinal();
    }

    /** What this key pressed twice stands for, or null when it is no key of its own. */
    DeadKey twice() {
        switch (this) {
            case BEPO_CIRCUMFLEX: return BEPO_CIRCUMFLEX_BELOW;
            case BEPO_ACUTE: return BEPO_DOUBLE_ACUTE;
            case BEPO_GRAVE: return BEPO_DOUBLE_GRAVE;
            case BEPO_DIAERESIS: return BEPO_DIAERESIS_BELOW;
            case BEPO_ABOVE_DOT: return BEPO_BELOW_DOT;
            case BEPO_BREVE: return BEPO_INVERTED_BREVE;
            case BEPO_TILDE: return BEPO_TILDE_BELOW;
            case BEPO_MACRON: return BEPO_MACRON_BELOW;
            case BEPO_HOOK: return BEPO_HOOK_TWICE;
            case BEPO_RING: return BEPO_RING_BELOW;
            case BEPO_SUPERSCRIPT: return BEPO_SUBSCRIPT;
            default: return null;
        }
    }

    /** Whether the key is a letter waiting to be more, rather than an accent waiting for a letter. */
    public boolean isLetter() {
        return ordinal() >= RU_YERU.ordinal() && ordinal() <= RU_TSE_CAPITAL.ordinal();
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
