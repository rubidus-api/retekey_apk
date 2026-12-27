package com.retekey;

import java.util.HashMap;
import java.util.Map;
import com.retekey.core.DeadKey;
import com.retekey.core.HardwareSemanticMapper;
import com.retekey.core.SemanticInput;

/**
 * A US physical keyboard typing each layout's language, from the Windows layout of that language
 * (kbdlayout.info's KLC files, read exactly): entries are registered where the layout differs from
 * US QWERTY (non-ASCII characters, moved Latin letters/punctuation, and shifted digits/symbols),
 * while identical US positions are left to delegate. A dead key is a name in braces and goes to
 * DeadKeyComposer (RFC-0011 G2-b); the ones Windows puts on AltGr are not here. Greek, Hebrew, Thai and Devanagari remap wholesale;
 * German adds its umlauts, ß and QWERTZ y/z swaps; French puts é è ç à ù on the digit row with
 * digits on Shift plus its AZERTY letter/punctuation swaps; Turkish types ı from the i key and i
 * from hardware.keycode.75. Persian has a hand-written mapper of its own for the ZWNJ; Korean,
 * Telex and romaji have theirs.
 */
final class HardwareLayoutTables {
    private static final Map<KeyboardLayoutId, Map<String, String[]>> TABLES = new HashMap<>();

    static {
        // Dvorak and Colemak are not language tables: their language is English and their keys
        // are ASCII. They are here because a physical keyboard's caps say QWERTY, and someone
        // typing Dvorak on the screen may want Dvorak — or Colemak — under their fingers too.
        // Which one is used is the user's choice per screen layout (HardwareLayoutChoice), not
        // the screen layout's own identity, which is why these two are registered like any other
        // table but reached through that choice.
        //
        // Each entry is a US key position and what the layout types there, unshifted then
        // shifted. The letter half of both tables is checked against this app's own soft Dvorak
        // and Colemak pages by HardwareLatinLayoutTest; the punctuation half is the standard
        // layouts', written out here.
        register(KeyboardLayoutId.EN_DVORAK, new String[] {
            // top row: ' , . p y f g c r l / =
            "hardware.key.q|'|\"",
            "hardware.key.w|,|<",
            "hardware.key.e|.|>",
            "hardware.key.r|p|P",
            "hardware.key.t|y|Y",
            "hardware.key.y|f|F",
            "hardware.key.u|g|G",
            "hardware.key.i|c|C",
            "hardware.key.o|r|R",
            "hardware.key.p|l|L",
            "hardware.keycode.71|/|?",
            "hardware.keycode.72|=|+",
            // home row: a o e u i d h t n s -
            "hardware.key.a|a|A",
            "hardware.key.s|o|O",
            "hardware.key.d|e|E",
            "hardware.key.f|u|U",
            "hardware.key.g|i|I",
            "hardware.key.h|d|D",
            "hardware.key.j|h|H",
            "hardware.key.k|t|T",
            "hardware.key.l|n|N",
            "hardware.keycode.74|s|S",
            "hardware.keycode.75|-|_",
            // bottom row: ; q j k x b m w v z
            "hardware.key.z|;|:",
            "hardware.key.x|q|Q",
            "hardware.key.c|j|J",
            "hardware.key.v|k|K",
            "hardware.key.b|x|X",
            "hardware.key.n|b|B",
            "hardware.key.m|m|M",
            "hardware.keycode.55|w|W",
            "hardware.keycode.56|v|V",
            "hardware.keycode.76|z|Z",
            // the two keys Dvorak moves the brackets to
            "hardware.keycode.69|[|{",
            "hardware.keycode.70|]|}",
        });
        register(KeyboardLayoutId.EN_COLEMAK, new String[] {
            // top row: q w f p g j l u y ;  — only the moved keys need an entry, but every
            // letter is listed so the soft-layout check has something to compare against.
            "hardware.key.q|q|Q",
            "hardware.key.w|w|W",
            "hardware.key.e|f|F",
            "hardware.key.r|p|P",
            "hardware.key.t|g|G",
            "hardware.key.y|j|J",
            "hardware.key.u|l|L",
            "hardware.key.i|u|U",
            "hardware.key.o|y|Y",
            "hardware.key.p|;|:",
            // home row: a r s t d h n e i o
            "hardware.key.a|a|A",
            "hardware.key.s|r|R",
            "hardware.key.d|s|S",
            "hardware.key.f|t|T",
            "hardware.key.g|d|D",
            "hardware.key.h|h|H",
            "hardware.key.j|n|N",
            "hardware.key.k|e|E",
            "hardware.key.l|i|I",
            "hardware.keycode.74|o|O",
            // bottom row: z x c v b k m — Colemak leaves , . / where QWERTY has them
            "hardware.key.z|z|Z",
            "hardware.key.x|x|X",
            "hardware.key.c|c|C",
            "hardware.key.v|v|V",
            "hardware.key.b|b|B",
            "hardware.key.n|k|K",
            "hardware.key.m|m|M",
        });
        // Turkish F (KBDTUF) and Bulgarian BDS 5237 (KBDBU), transcribed from Microsoft's own
        // layout tables, which give every key by codepoint. Both are alternatives to a layout
        // this keyboard already had — Turkish Q and Bulgarian Phonetic — so which one a physical
        // keyboard follows is the user's choice (HardwareLayoutChoice), not the language's.
        // The letters are cross-checked against the soft pages by HardwareScriptLayoutTest.
        register(KeyboardLayoutId.TR_F, new String[] {
            // f g ğ ı o d r n h p q w
            "hardware.key.q|f|F",
            "hardware.key.w|g|G",
            "hardware.key.e|ğ|Ğ",
            "hardware.key.r|ı|I",
            "hardware.key.t|o|O",
            "hardware.key.y|d|D",
            "hardware.key.u|r|R",
            "hardware.key.i|n|N",
            "hardware.key.o|h|H",
            "hardware.key.p|p|P",
            "hardware.keycode.71|q|Q",
            "hardware.keycode.72|w|W",
            // u i e a ü t k m l y ş, then x on the key ISO calls #
            "hardware.key.a|u|U",
            "hardware.key.s|i|İ",
            "hardware.key.d|e|E",
            "hardware.key.f|a|A",
            "hardware.key.g|ü|Ü",
            "hardware.key.h|t|T",
            "hardware.key.j|k|K",
            "hardware.key.k|m|M",
            "hardware.key.l|l|L",
            "hardware.keycode.74|y|Y",
            "hardware.keycode.75|ş|Ş",
            "hardware.keycode.73|x|X",
            // j ö v c ç z s b . ,
            "hardware.key.z|j|J",
            "hardware.key.x|ö|Ö",
            "hardware.key.c|v|V",
            "hardware.key.v|c|C",
            "hardware.key.b|ç|Ç",
            "hardware.key.n|z|Z",
            "hardware.key.m|s|S",
            "hardware.keycode.55|b|B",
            "hardware.keycode.56|.|:",
            "hardware.keycode.76|,|;",
            // the two keys either side of the digits
            "hardware.keycode.10||{CIRCUMFLEX}",
            "hardware.keycode.69|/|?",
            "hardware.keycode.70|-|_",
        });
        register(KeyboardLayoutId.BG_BDS, new String[] {
            // , у е и ш щ к с д з ц ;
            "hardware.key.q|,|ы",
            "hardware.key.w|у|У",
            "hardware.key.e|е|Е",
            "hardware.key.r|и|И",
            "hardware.key.t|ш|Ш",
            "hardware.key.y|щ|Щ",
            "hardware.key.u|к|К",
            "hardware.key.i|с|С",
            "hardware.key.o|д|Д",
            "hardware.key.p|з|З",
            "hardware.keycode.71|ц|Ц",
            "hardware.keycode.72|;|§",
            // ь я а о ж г т н в м ч
            "hardware.key.a|ь|Ь",
            "hardware.key.s|я|Я",
            "hardware.key.d|а|А",
            "hardware.key.f|о|О",
            "hardware.key.g|ж|Ж",
            "hardware.key.h|г|Г",
            "hardware.key.j|т|Т",
            "hardware.key.k|н|Н",
            "hardware.key.l|в|В",
            "hardware.keycode.74|м|М",
            "hardware.keycode.75|ч|Ч",
            // ю й ъ э ф х п р л б
            "hardware.key.z|ю|Ю",
            "hardware.key.x|й|Й",
            "hardware.key.c|ъ|Ъ",
            "hardware.key.v|э|Э",
            "hardware.key.b|ф|Ф",
            "hardware.key.n|х|Х",
            "hardware.key.m|п|П",
            "hardware.keycode.55|р|Р",
            "hardware.keycode.56|л|Л",
            "hardware.keycode.76|б|Б",
            // BDS puts the full stop and the hyphen where a US keyboard has the digits' neighbours
            "hardware.keycode.69|-|І",
            "hardware.keycode.70|.|V",
        });
        // Thai Pattachote (KBDTH1), both halves, from Microsoft's own table. Thai has no case, so
        // the "shifted" column is the layout's second set of characters rather than capitals —
        // the same pairs the soft page offers as an up-flick.
        register(KeyboardLayoutId.TH_PATTACHOTE, new String[] {
            "hardware.key.q|\u0E47|\u0E4A",
            "hardware.key.w|\u0E15|\u0E24",
            "hardware.key.e|\u0E22|\u0E46",
            "hardware.key.r|\u0E2D|\u0E0D",
            "hardware.key.t|\u0E23|\u0E29",
            "hardware.key.y|\u0E48|\u0E36",
            "hardware.key.u|\u0E14|\u0E1D",
            "hardware.key.i|\u0E21|\u0E0B",
            "hardware.key.o|\u0E27|\u0E16",
            "hardware.key.p|\u0E41|\u0E12",
            "hardware.keycode.71|\u0E43|\u0E2F",
            "hardware.keycode.72|\u0E0C|\u0E26",
            "hardware.key.a|\u0E49|\u0E4B",
            "hardware.key.s|\u0E17|\u0E18",
            "hardware.key.d|\u0E07|\u0E33",
            "hardware.key.f|\u0E01|\u0E13",
            "hardware.key.g|\u0E31|\u0E4C",
            "hardware.key.h|\u0E35|\u0E37",
            "hardware.key.j|\u0E32|\u0E1C",
            "hardware.key.k|\u0E19|\u0E0A",
            "hardware.key.l|\u0E40|\u0E42",
            "hardware.keycode.74|\u0E44|\u0E06",
            "hardware.keycode.75|\u0E02|\u0E11",
            "hardware.key.z|\u0E1A|\u0E0E",
            "hardware.key.x|\u0E1B|\u0E0F",
            "hardware.key.c|\u0E25|\u0E10",
            "hardware.key.v|\u0E2B|\u0E20",
            "hardware.key.b|\u0E34|\u0E31",
            "hardware.key.n|\u0E04|\u0E28",
            "hardware.key.m|\u0E2A|\u0E2E",
            "hardware.keycode.55|\u0E30|\u0E1F",
            "hardware.keycode.56|\u0E08|\u0E09",
            "hardware.keycode.76|\u0E1E|\u0E2C",
            // KBDTH1 digit row (incl. ู/ุ on US 6 / keycode 13)
            "hardware.keycode.8|=|+",
            "hardware.keycode.9|\u0E52|\"",
            "hardware.keycode.10|\u0E53|/",
            "hardware.keycode.11|\u0E54|,",
            "hardware.keycode.12|\u0E55|?",
            "hardware.keycode.13|\u0E39|\u0E38",
            "hardware.keycode.14|\u0E57|_",
            "hardware.keycode.15|\u0E58|.",
            "hardware.keycode.16|\u0E59|(",
            "hardware.keycode.7|\u0E50|)",
        });
        register(KeyboardLayoutId.EL_QWERTY, new String[] {  // KBDHE, by scan code = US position
            "hardware.key.a|α|Α",
            "hardware.key.b|β|Β",
            "hardware.key.c|ψ|Ψ",
            "hardware.key.d|δ|Δ",
            "hardware.key.e|ε|Ε",
            "hardware.key.f|φ|Φ",
            "hardware.key.g|γ|Γ",
            "hardware.key.h|η|Η",
            "hardware.key.i|ι|Ι",
            "hardware.key.j|ξ|Ξ",
            "hardware.key.k|κ|Κ",
            "hardware.key.l|λ|Λ",
            "hardware.key.m|μ|Μ",
            "hardware.key.n|ν|Ν",
            "hardware.key.o|ο|Ο",
            "hardware.key.p|π|Π",
            "hardware.key.q|;|:",
            "hardware.key.r|ρ|Ρ",
            "hardware.key.s|σ|Σ",
            "hardware.key.t|τ|Τ",
            "hardware.key.u|θ|Θ",
            "hardware.key.v|ω|Ω",
            "hardware.key.w|ς|{DIALYTIKA_TONOS}",
            "hardware.keycode.74|{TONOS}|{DIALYTIKA}",
            "hardware.key.x|χ|Χ",
            "hardware.key.y|υ|Υ",
            "hardware.key.z|ζ|Ζ",
        });
        register(KeyboardLayoutId.HE_STANDARD, new String[] {  // KBDHEB, by scan code = US position
            "hardware.key.a|ש|",
            "hardware.key.b|נ|",
            "hardware.key.c|ב|",
            "hardware.key.d|ג|",
            "hardware.key.e|ק|",
            "hardware.key.f|כ|",
            "hardware.key.g|ע|",
            "hardware.key.h|י|",
            "hardware.key.i|ן|",
            "hardware.key.j|ח|",
            "hardware.key.k|ל|",
            "hardware.key.l|ך|",
            "hardware.key.m|צ|",
            "hardware.key.n|מ|",
            "hardware.key.o|ם|",
            "hardware.key.p|פ|",
            "hardware.key.q|/|",
            "hardware.key.r|ר|",
            "hardware.key.s|ד|",
            "hardware.key.t|א|",
            "hardware.key.u|ו|",
            "hardware.key.v|ה|",
            "hardware.key.w|'|",
            "hardware.key.x|ס|",
            "hardware.key.y|ט|",
            "hardware.key.z|ז|",
            "hardware.keycode.55|ת|",
            "hardware.keycode.56|ץ|",
            "hardware.keycode.74|ף|",
        });
        register(KeyboardLayoutId.FR_AZERTY, new String[] {  // KBDFR, by scan code = US position
            "hardware.key.q|a|A",
            "hardware.key.w|z|Z",
            "hardware.key.a|q|Q",
            "hardware.key.z|w|W",
            "hardware.key.m|,|?",
            "hardware.keycode.8|&|1",
            "hardware.keycode.9|é|2",
            "hardware.keycode.10|\"|3",
            "hardware.keycode.11|'|4",
            "hardware.keycode.12|(|5",
            "hardware.keycode.13|-|6",
            "hardware.keycode.14|è|7",
            "hardware.keycode.15|_|8",
            "hardware.keycode.16|ç|9",
            "hardware.keycode.7|à|0",
            "hardware.keycode.55|;|.",
            "hardware.keycode.56|:|/",
            "hardware.keycode.68|²|",
            "hardware.keycode.69||°",
            "hardware.keycode.71|{CIRCUMFLEX}|{DIAERESIS}",
            "hardware.keycode.72||£",
            "hardware.keycode.73||µ",
            "hardware.keycode.74|m|M",
            "hardware.keycode.75|ù|",
            "hardware.keycode.76||§",
        });
        register(KeyboardLayoutId.DE_QWERTZ, new String[] {  // KBDGR, by scan code = US position
            "hardware.key.y|z|Z",
            "hardware.key.z|y|Y",
            "hardware.keycode.10||§",
            "hardware.keycode.56|.|:",
            "hardware.keycode.68|{CIRCUMFLEX}|°",
            "hardware.keycode.69|ß|",
            "hardware.keycode.70|{ACUTE}|{GRAVE}",
            "hardware.keycode.71|ü|Ü",
            "hardware.keycode.74|ö|Ö",
            "hardware.keycode.75|ä|Ä",
        });
        register(KeyboardLayoutId.TR_QWERTY, new String[] {  // KBDTUQ, by scan code = US position
            "hardware.key.i|ı|I",
            "hardware.keycode.10||{CIRCUMFLEX}",
            "hardware.keycode.55|ö|Ö",
            "hardware.keycode.56|ç|Ç",
            "hardware.keycode.68||é",
            "hardware.keycode.71|ğ|Ğ",
            "hardware.keycode.72|ü|Ü",
            "hardware.keycode.74|ş|Ş",
            "hardware.keycode.75|i|İ",
        });
        register(KeyboardLayoutId.ES_QWERTY, new String[] {  // KBDSP, by scan code = US position
            "hardware.keycode.10||·",
            "hardware.keycode.68|º|ª",
            "hardware.keycode.70|¡|¿",
            "hardware.keycode.71|{GRAVE}|{CIRCUMFLEX}",
            "hardware.keycode.75|{ACUTE}|{DIAERESIS}",
            "hardware.keycode.73|ç|Ç",
            "hardware.keycode.74|ñ|Ñ",
        });
        register(KeyboardLayoutId.PL_QWERTY, new String[] {  // KBDPL1: US but for its dead tilde
            "hardware.keycode.68||{POLISH}",
        });
        register(KeyboardLayoutId.RU_PHONETIC, new String[] {  // KBDRUM, by scan code = US position
            "hardware.key.q|я|Я",
            "hardware.key.w|ш|Ш",
            "hardware.key.e|е|Е",
            "hardware.key.r|р|Р",
            "hardware.key.t|т|Т",
            "hardware.key.y|{RU_YERU}|{RU_YERU_CAPITAL}",
            "hardware.key.u|у|У",
            "hardware.key.i|и|И",
            "hardware.key.o|о|О",
            "hardware.key.p|п|П",
            "hardware.key.a|а|А",
            "hardware.key.s|{RU_ES}|{RU_ES_CAPITAL}",
            "hardware.key.d|д|Д",
            "hardware.key.f|ф|Ф",
            "hardware.key.g|г|Г",
            "hardware.key.h|х|Х",
            "hardware.key.j|{RU_SHORT_I}|{RU_SHORT_I_CAPITAL}",
            "hardware.key.k|к|К",
            "hardware.key.l|л|Л",
            "hardware.keycode.75|ь|Ь",
            "hardware.keycode.68|ъ|Ъ",
            "hardware.key.z|з|З",
            "hardware.key.x|ж|Ж",
            "hardware.key.c|{RU_TSE}|{RU_TSE_CAPITAL}",
            "hardware.key.v|в|В",
            "hardware.key.b|б|Б",
            "hardware.key.n|н|Н",
            "hardware.key.m|м|М",
            "hardware.keycode.9||\"",
            "hardware.keycode.10||№",
            "hardware.keycode.11||;",
            "hardware.keycode.13||:",
            "hardware.keycode.14||?",
            "hardware.keycode.73||/",
        });
        register(KeyboardLayoutId.PT_QWERTY, new String[] {  // KBDPO, by scan code = US position
            "hardware.keycode.70|«|»",
            "hardware.keycode.72|{ACUTE}|{GRAVE}",
            "hardware.keycode.73|{TILDE}|{CIRCUMFLEX}",
            "hardware.keycode.74|ç|Ç",
            "hardware.keycode.75|º|ª",
        });
        register(KeyboardLayoutId.IT_QWERTY, new String[] {  // KBDIT, by scan code = US position
            "hardware.keycode.10||£",
            "hardware.keycode.70|ì|",
            "hardware.keycode.71|è|é",
            "hardware.keycode.73|ù|§",
            "hardware.keycode.74|ò|ç",
            "hardware.keycode.75|à|°",
        });
        register(KeyboardLayoutId.TH_KEDMANEE, new String[] {  // KBDTH0, by scan code = US position
            "hardware.key.a|ฟ|ฤ",
            "hardware.key.b|ิ|ฺ",
            "hardware.key.c|แ|ฉ",
            "hardware.key.d|ก|ฏ",
            "hardware.key.e|ำ|ฎ",
            "hardware.key.f|ด|โ",
            "hardware.key.g|เ|ฌ",
            "hardware.key.h|้|็",
            "hardware.key.i|ร|ณ",
            "hardware.key.j|่|๋",
            "hardware.key.k|า|ษ",
            "hardware.key.l|ส|ศ",
            "hardware.key.m|ท|",
            "hardware.key.n|ื|์",
            "hardware.key.o|น|ฯ",
            "hardware.key.p|ย|ญ",
            "hardware.key.q|ๆ|๐",
            "hardware.key.r|พ|ฑ",
            "hardware.key.s|ห|ฆ",
            "hardware.key.t|ะ|ธ",
            "hardware.key.u|ี|๊",
            "hardware.key.v|อ|ฮ",
            "hardware.key.w|ไ|",
            "hardware.key.x|ป|",
            "hardware.key.y|ั|ํ",
            "hardware.key.z|ผ|",
            "hardware.keycode.10||๒",
            "hardware.keycode.11|ภ|๓",
            "hardware.keycode.12|ถ|๔",
            "hardware.keycode.13|ุ|ู",
            "hardware.keycode.14|ึ|฿",
            "hardware.keycode.15|ค|๕",
            "hardware.keycode.16|ต|๖",
            "hardware.keycode.55|ม|ฒ",
            "hardware.keycode.56|ใ|ฬ",
            "hardware.keycode.69|ข|๘",
            "hardware.keycode.70|ช|๙",
            "hardware.keycode.71|บ|ฐ",
            "hardware.keycode.72|ล|",
            "hardware.keycode.73|ฃ|ฅ",
            "hardware.keycode.74|ว|ซ",
            "hardware.keycode.75|ง|",
            "hardware.keycode.76|ฝ|ฦ",
            "hardware.keycode.7|จ|๗",
            "hardware.keycode.8|ๅ|",
            "hardware.keycode.9||๑",
        });
        register(KeyboardLayoutId.HI_INSCRIPT, new String[] {  // KBDINHIN, by scan code = US position
            "hardware.key.a|ो|ओ",
            "hardware.key.b|व|",
            "hardware.key.c|म|ण",
            "hardware.key.d|्|अ",
            "hardware.key.e|ा|आ",
            "hardware.key.f|ि|इ",
            "hardware.key.g|ु|उ",
            "hardware.key.h|प|फ",
            "hardware.key.i|ग|घ",
            "hardware.key.j|र|ऱ",
            "hardware.key.k|क|ख",
            "hardware.key.l|त|थ",
            "hardware.key.m|स|श",
            "hardware.key.n|ल|ळ",
            "hardware.key.o|द|ध",
            "hardware.key.p|ज|झ",
            "hardware.key.q|ौ|औ",
            "hardware.key.r|ी|ई",
            "hardware.key.s|े|ए",
            "hardware.key.t|ू|ऊ",
            "hardware.key.u|ह|ङ",
            "hardware.key.v|न|",
            "hardware.key.w|ै|ऐ",
            "hardware.key.x|ं|ँ",
            "hardware.key.y|ब|भ",
            "hardware.keycode.55||ष",
            "hardware.keycode.56||।",
            "hardware.keycode.69||ः",
            "hardware.keycode.70|ृ|ऋ",
            "hardware.keycode.71|ड|ढ",
            "hardware.keycode.72|़|ञ",
            "hardware.keycode.73|ॉ|ऑ",
            "hardware.keycode.74|च|छ",
            "hardware.keycode.75|ट|ठ",
            "hardware.keycode.76|य|य़",
            "hardware.keycode.8||ऍ",
            "hardware.keycode.9||ॅ",
        });
        register(KeyboardLayoutId.RU_JCUKEN, new String[] {  // KBDRU, by scan code = US position
            "hardware.key.a|ф|Ф",
            "hardware.key.b|и|И",
            "hardware.key.c|с|С",
            "hardware.key.d|в|В",
            "hardware.key.e|у|У",
            "hardware.key.f|а|А",
            "hardware.key.g|п|П",
            "hardware.key.h|р|Р",
            "hardware.key.i|ш|Ш",
            "hardware.key.j|о|О",
            "hardware.key.k|л|Л",
            "hardware.key.l|д|Д",
            "hardware.key.m|ь|Ь",
            "hardware.key.n|т|Т",
            "hardware.key.o|щ|Щ",
            "hardware.key.p|з|З",
            "hardware.key.q|й|Й",
            "hardware.key.r|к|К",
            "hardware.key.s|ы|Ы",
            "hardware.key.t|е|Е",
            "hardware.key.u|г|Г",
            "hardware.key.v|м|М",
            "hardware.key.w|ц|Ц",
            "hardware.key.x|ч|Ч",
            "hardware.key.y|н|Н",
            "hardware.key.z|я|Я",
            "hardware.keycode.10||№",
            "hardware.keycode.55|б|Б",
            "hardware.keycode.56|ю|Ю",
            "hardware.keycode.68|ё|Ё",
            "hardware.keycode.71|х|Х",
            "hardware.keycode.72|ъ|Ъ",
            "hardware.keycode.74|ж|Ж",
            "hardware.keycode.75|э|Э",
        });
        register(KeyboardLayoutId.UK_JCUKEN, new String[] {  // KBDUR, by scan code = US position
            "hardware.key.a|ф|Ф",
            "hardware.key.b|и|И",
            "hardware.key.c|с|С",
            "hardware.key.d|в|В",
            "hardware.key.e|у|У",
            "hardware.key.f|а|А",
            "hardware.key.g|п|П",
            "hardware.key.h|р|Р",
            "hardware.key.i|ш|Ш",
            "hardware.key.j|о|О",
            "hardware.key.k|л|Л",
            "hardware.key.l|д|Д",
            "hardware.key.m|ь|Ь",
            "hardware.key.n|т|Т",
            "hardware.key.o|щ|Щ",
            "hardware.key.p|з|З",
            "hardware.key.q|й|Й",
            "hardware.key.r|к|К",
            "hardware.key.s|і|І",
            "hardware.key.t|е|Е",
            "hardware.key.u|г|Г",
            "hardware.key.v|м|М",
            "hardware.key.w|ц|Ц",
            "hardware.key.x|ч|Ч",
            "hardware.key.y|н|Н",
            "hardware.key.z|я|Я",
            "hardware.keycode.10||№",
            "hardware.keycode.55|б|Б",
            "hardware.keycode.56|ю|Ю",
            "hardware.keycode.68|ґ|Ґ",
            "hardware.keycode.71|х|Х",
            "hardware.keycode.72|ї|Ї",
            "hardware.keycode.74|ж|Ж",
            "hardware.keycode.75|є|Є",
        });
        register(KeyboardLayoutId.BG_PHONETIC, new String[] {  // KBDBGPH, by scan code = US position
            "hardware.key.a|а|А",
            "hardware.key.b|б|Б",
            "hardware.key.c|ц|Ц",
            "hardware.key.d|д|Д",
            "hardware.key.e|е|Е",
            "hardware.key.f|ф|Ф",
            "hardware.key.g|г|Г",
            "hardware.key.h|х|Х",
            "hardware.key.i|и|И",
            "hardware.key.j|й|Й",
            "hardware.key.k|к|К",
            "hardware.key.l|л|Л",
            "hardware.key.m|м|М",
            "hardware.key.n|н|Н",
            "hardware.key.o|о|О",
            "hardware.key.p|п|П",
            "hardware.key.q|ч|Ч",
            "hardware.key.r|р|Р",
            "hardware.key.s|с|С",
            "hardware.key.t|т|Т",
            "hardware.key.u|у|У",
            "hardware.key.v|в|В",
            "hardware.key.w|ш|Ш",
            "hardware.key.x|ж|Ж",
            "hardware.key.y|ъ|Ъ",
            "hardware.key.z|з|З",
            "hardware.keycode.10||№",
            "hardware.keycode.13||€",
            "hardware.keycode.14||§",
            "hardware.keycode.55||„",
            "hardware.keycode.56||“",
            "hardware.keycode.68|ю|Ю",
            "hardware.keycode.69||–",
            "hardware.keycode.71|я|Я",
            "hardware.keycode.72|щ|Щ",
            "hardware.keycode.73|ь|ѝ",
        });
        register(KeyboardLayoutId.MK_STANDARD, new String[] {  // KBDMACST, by scan code = US position
            "hardware.key.a|а|А",
            "hardware.key.b|б|Б",
            "hardware.key.c|ц|Ц",
            "hardware.key.d|д|Д",
            "hardware.key.e|е|Е",
            "hardware.key.f|ф|Ф",
            "hardware.key.g|г|Г",
            "hardware.key.h|х|Х",
            "hardware.key.i|и|И",
            "hardware.key.j|ј|Ј",
            "hardware.key.k|к|К",
            "hardware.key.l|л|Л",
            "hardware.key.m|м|М",
            "hardware.key.n|н|Н",
            "hardware.key.o|о|О",
            "hardware.key.p|п|П",
            "hardware.key.q|љ|Љ",
            "hardware.key.r|р|Р",
            "hardware.key.s|с|С",
            "hardware.key.t|т|Т",
            "hardware.key.u|у|У",
            "hardware.key.v|в|В",
            "hardware.key.w|њ|Њ",
            "hardware.key.x|џ|Џ",
            "hardware.key.y|ѕ|Ѕ",
            "hardware.key.z|з|З",
            "hardware.keycode.10||“",
            "hardware.keycode.13||‚",
            "hardware.keycode.14||‘",
            "hardware.keycode.68|ѝ|Ѝ",
            "hardware.keycode.71|ш|Ш",
            "hardware.keycode.72|ѓ|Ѓ",
            "hardware.keycode.73|ж|Ж",
            "hardware.keycode.74|ч|Ч",
            "hardware.keycode.75|ќ|Ќ",
            "hardware.keycode.9||„",
        });
        register(KeyboardLayoutId.SR_CYRILLIC, new String[] {  // KBDYCC, by scan code = US position
            "hardware.key.a|а|А",
            "hardware.key.b|б|Б",
            "hardware.key.c|ц|Ц",
            "hardware.key.d|д|Д",
            "hardware.key.e|е|Е",
            "hardware.key.f|ф|Ф",
            "hardware.key.g|г|Г",
            "hardware.key.h|х|Х",
            "hardware.key.i|и|И",
            "hardware.key.j|ј|Ј",
            "hardware.key.k|к|К",
            "hardware.key.l|л|Л",
            "hardware.key.m|м|М",
            "hardware.key.n|н|Н",
            "hardware.key.o|о|О",
            "hardware.key.p|п|П",
            "hardware.key.q|љ|Љ",
            "hardware.key.r|р|Р",
            "hardware.key.s|с|С",
            "hardware.key.t|т|Т",
            "hardware.key.u|у|У",
            "hardware.key.v|в|В",
            "hardware.key.w|њ|Њ",
            "hardware.key.x|џ|Џ",
            "hardware.key.y|з|З",
            "hardware.key.z|ѕ|Ѕ",
            "hardware.keycode.71|ш|Ш",
            "hardware.keycode.72|ђ|Ђ",
            "hardware.keycode.73|ж|Ж",
            "hardware.keycode.74|ч|Ч",
            "hardware.keycode.75|ћ|Ћ",
        });
        register(KeyboardLayoutId.AR_101, new String[] {  // KBDA1, by scan code = US position
            "hardware.key.a|ش|ِ",
            "hardware.key.b|لا|لآ",
            "hardware.key.c|ؤ|",
            "hardware.key.d|ي|",
            "hardware.key.e|ث|ُ",
            "hardware.key.f|ب|",
            "hardware.key.g|ل|",
            "hardware.key.h|ا|أ",
            "hardware.key.i|ه|÷",
            "hardware.key.j|ت|ـ",
            "hardware.key.k|ن|،",
            "hardware.key.l|م|",
            "hardware.key.m|ة|’",
            "hardware.key.n|ى|آ",
            "hardware.key.o|خ|×",
            "hardware.key.p|ح|؛",
            "hardware.key.q|ض|َ",
            "hardware.key.r|ق|ٌ",
            "hardware.key.s|س|ٍ",
            "hardware.key.t|ف|",
            "hardware.key.u|ع|‘",
            "hardware.key.v|ر|",
            "hardware.key.w|ص|ً",
            "hardware.key.x|ء|ْ",
            "hardware.key.y|غ|إ",
            "hardware.key.z|ئ|",
            "hardware.keycode.55|و|",
            "hardware.keycode.56|ز|",
            "hardware.keycode.68|ذ|ّ",
            "hardware.keycode.71|ج|",
            "hardware.keycode.72|د|",
            "hardware.keycode.74|ك|",
            "hardware.keycode.75|ط|",
            "hardware.keycode.76|ظ|؟",
        });
        register(KeyboardLayoutId.UR_PHONETIC, new String[] {  // KBDURDU, by scan code = US position
            "hardware.key.a|م|ژ",
            "hardware.key.b|ش|ؤ",
            "hardware.key.c|ے|ۓ",
            "hardware.key.d|ر|ڑ",
            "hardware.key.e|ھ|ذ",
            "hardware.key.f|ن|ں",
            "hardware.key.g|ل|ۂ",
            "hardware.key.h|ہ|ء",
            "hardware.key.i|ب|ـ",
            "hardware.key.j|ا|آ",
            "hardware.key.k|ک|گ",
            "hardware.key.l|ی|ي",
            "hardware.key.m|ع|‏",
            "hardware.key.n|غ|ئ",
            "hardware.key.o|ج|چ",
            "hardware.key.p|ح|خ",
            "hardware.key.q|ط|ظ",
            "hardware.key.r|د|ڈ",
            "hardware.key.s|و|ز",
            "hardware.key.t|ٹ|ث",
            "hardware.key.u|ت|ۃ",
            "hardware.key.v|س|‎",
            "hardware.key.w|ص|ض",
            "hardware.key.x|ف|‌",
            "hardware.key.y|پ|ّ",
            "hardware.key.z|ق|‍",
            "hardware.keycode.12||٪",
            "hardware.keycode.14||ۖ",
            "hardware.keycode.15||٭",
            "hardware.keycode.55|،|",
            "hardware.keycode.56|۔|",
            "hardware.keycode.74|؛|",
            "hardware.keycode.76||؟",
        });
        register(KeyboardLayoutId.KA_QWERTY, new String[] {  // KBDGEO, by scan code = US position
            "hardware.key.a|ფ|ფ",
            "hardware.key.b|მ|მ",
            "hardware.key.c|ყ|ყ",
            "hardware.key.d|ვ|ვ",
            "hardware.key.e|უ|უ",
            "hardware.key.f|თ|თ",
            "hardware.key.g|ა|ა",
            "hardware.key.h|პ|პ",
            "hardware.key.i|შ|შ",
            "hardware.key.j|რ|რ",
            "hardware.key.k|ო|ო",
            "hardware.key.l|ლ|ლ",
            "hardware.key.m|ტ|ტ",
            "hardware.key.n|ი|ი",
            "hardware.key.o|წ|წ",
            "hardware.key.p|ზ|ზ",
            "hardware.key.q|ღ|ღ",
            "hardware.key.r|კ|კ",
            "hardware.key.s|ძ|ძ",
            "hardware.key.t|ე|ე",
            "hardware.key.u|გ|გ",
            "hardware.key.v|ს|ს",
            "hardware.key.w|ჯ|ჯ",
            "hardware.key.x|ჩ|ჩ",
            "hardware.key.y|ნ|ნ",
            "hardware.key.z|ჭ|ჭ",
            "hardware.keycode.10|№|",
            "hardware.keycode.11|§|",
            "hardware.keycode.55|ქ|ქ",
            "hardware.keycode.56|ბ|ბ",
            "hardware.keycode.68|„|“",
            "hardware.keycode.69|–|",
            "hardware.keycode.71|ხ|ხ",
            "hardware.keycode.72|ც|ც",
            "hardware.keycode.74|დ|დ",
            "hardware.keycode.75|ჟ|ჟ",
            "hardware.keycode.76|ჰ|ჰ",
        });
        register(KeyboardLayoutId.HY_EASTERN, new String[] {  // KBDARME, by scan code = US position
            "hardware.key.a|ա|Ա",
            "hardware.key.b|բ|Բ",
            "hardware.key.c|գ|Գ",
            "hardware.key.d|դ|Դ",
            "hardware.key.e|է|Է",
            "hardware.key.f|ֆ|Ֆ",
            "hardware.key.g|ք|Ք",
            "hardware.key.h|հ|Հ",
            "hardware.key.i|ի|Ի",
            "hardware.key.j|ճ|Ճ",
            "hardware.key.k|կ|Կ",
            "hardware.key.l|լ|Լ",
            "hardware.key.m|մ|Մ",
            "hardware.key.n|ն|Ն",
            "hardware.key.o|ո|Ո",
            "hardware.key.p|պ|Պ",
            "hardware.key.q|խ|Խ",
            "hardware.key.r|ր|Ր",
            "hardware.key.s|ս|Ս",
            "hardware.key.t|տ|Տ",
            "hardware.key.u|ը|Ը",
            "hardware.key.v|վ|Վ",
            "hardware.key.w|ւ|Ւ",
            "hardware.key.x|ց|Ց",
            "hardware.key.y|ե|Ե",
            "hardware.key.z|զ|Զ",
            "hardware.keycode.10|յ|Յ",
            "hardware.keycode.11|՛|",
            "hardware.keycode.14||և",
            "hardware.keycode.15|«|",
            "hardware.keycode.16|»|",
            "hardware.keycode.55|շ|Շ",
            "hardware.keycode.56|ղ|Ղ",
            "hardware.keycode.68|՝|՜",
            "hardware.keycode.69|ռ|Ռ",
            "hardware.keycode.70|ժ|Ժ",
            "hardware.keycode.71|չ|Չ",
            "hardware.keycode.72|ջ|Ջ",
            "hardware.keycode.73||՞",
            "hardware.keycode.74|թ|Թ",
            "hardware.keycode.75|փ|Փ",
            "hardware.keycode.76|ծ|Ծ",
            "hardware.keycode.7|օ|Օ",
            "hardware.keycode.9|ձ|Ձ",
        });
        registerIpa();
    }

    private HardwareLayoutTables() {
    }

    /**
     * The IPA page, read off the same table the keys on the glass are drawn from: a US keyboard
     * carries none of these symbols, so every letter position is remapped — unshifted is the
     * symbol, shifted is the plain letter, exactly as the two pages read.
     */
    private static void registerIpa() {
        Map<String, String[]> table = new HashMap<>();
        for (int row = 0; row < IpaKeys.POSITIONS.length; row++) {
            String[] positions = IpaKeys.POSITIONS[row];
            for (int column = 0; column < positions.length; column++) {
                String position = positions[column];
                table.put(
                    position.startsWith("keycode.")
                        ? "hardware." + position : "hardware.key." + position,
                    new String[] {
                        IpaKeys.typed(IpaKeys.SYMBOLS[row][column]),
                        IpaKeys.typed(IpaKeys.LETTERS[row][column])
                    });
            }
        }
        TABLES.put(KeyboardLayoutId.ETC_IPA, table);
    }

    private static void register(KeyboardLayoutId id, String[] entries) {
        Map<String, String[]> table = new HashMap<>();
        for (String entry : entries) {
            String[] parts = entry.split("\\|", -1);
            table.put(parts[0], new String[] {
                typed(parts[1]),
                typed(parts[2])
            });
        }
        TABLES.put(id, table);
    }

    /** One half of an entry: nothing, text, or a dead key by name in braces. */
    private static String typed(String half) {
        if (half.isEmpty()) {
            return null;
        }
        return half.length() > 2 && half.startsWith("{") && half.endsWith("}")
            ? DeadKey.valueOf(half.substring(1, half.length() - 1)).marker() : half;
    }

    /** Whether this layout has a dead key, and so needs {@code DeadKeyComposer} behind it. */
    static boolean hasDeadKeys(KeyboardLayoutId id) {
        if (id == KeyboardLayoutId.FR_BEPO) {
            return true;
        }
        Map<String, String[]> table = TABLES.get(id);
        if (table == null) {
            return false;
        }
        for (String[] pair : table.values()) {
            if (DeadKey.of(pair[0]) != null || DeadKey.of(pair[1]) != null) {
                return true;
            }
        }
        return false;
    }

    /** The mapper for a layout, or null when the layout has no hardware table here. */
    static HardwareSemanticMapper of(KeyboardLayoutId id) {
        if (id == KeyboardLayoutId.FR_BEPO) {
            return BepoHardwareLayout.MAPPER;
        }
        final Map<String, String[]> table = TABLES.get(id);
        if (table == null) {
            return null;
        }
        return new HardwareSemanticMapper() {
            @Override
            public SemanticInput map(String stableKeyId, boolean shift) {
                return map(stableKeyId, shift, false);
            }

            @Override
            public SemanticInput map(String stableKeyId, boolean shift, boolean capsLock) {
                String[] pair = stableKeyId == null ? null : table.get(stableKeyId);
                if (pair == null) {
                    return null;
                }
                boolean effectiveShift = isCasedLetterPair(pair) ? (shift ^ capsLock) : shift;
                String text = pair[effectiveShift ? 1 : 0];
                return text == null ? null : SemanticInput.text(text);
            }
        };
    }

    private static boolean isCasedLetterPair(String[] pair) {
        String lower = DeadKey.plain(pair[0]);
        String upper = DeadKey.plain(pair[1]);
        if (lower == null || upper == null || lower.equals(upper)) {
            return false;
        }
        if (lower.codePointCount(0, lower.length()) != 1
                || upper.codePointCount(0, upper.length()) != 1) {
            return false;
        }
        int cp0 = lower.codePointAt(0);
        int cp1 = upper.codePointAt(0);
        return Character.isLetter(cp0) && Character.isLetter(cp1)
            && ((Character.isLowerCase(cp0) && Character.isUpperCase(cp1))
                || (Character.isUpperCase(cp0) && Character.isLowerCase(cp1)));
    }
}
