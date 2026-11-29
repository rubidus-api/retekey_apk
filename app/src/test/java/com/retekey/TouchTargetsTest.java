package com.retekey;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Costly keys give the edge they share with a typing key to that key. */
public final class TouchTargetsTest {
    private static final int W = 480;
    private static final int H = 200;

    private static String at(KeyboardLayout layout, float x, float y) {
        int[] t = TouchTargets.resolve(layout, W, H, x, y);
        return layout.rows().get(t[0]).get(t[1]).stableKeyId();
    }

    private static String at(KeyboardLayout layout, float x, float y, JamoExpectation.Kind expected) {
        int[] t = TouchTargets.resolve(layout, W, H, x, y, expected);
        return layout.rows().get(t[0]).get(t[1]).stableKeyId();
    }

    private static float colEdge(KeyboardLayout l, int column) {
        return l.columnEdge(column, W);
    }

    @Test
    public void aNearMissBeside123TypesTheHangulKey() {
        KeyboardLayout cji = KeyboardLayouts.phone(KeyboardLayoutId.KO_CHEONJIIN, PhoneOverlay.NONE);
        float boundary = colEdge(cji, 2);          // 123 is column 1; ㅣ starts at column 2
        float cell = colEdge(cji, 2) - colEdge(cji, 1);
        float y = cji.rowEdge(0, H) + 10;
        assertEquals("touch.cheonjiin.i", at(cji, boundary - cell * 0.2f, y));
        assertEquals("the middle of 123 is still 123",
            "touch.phone.overlay.digits", at(cji, boundary - cell * 0.6f, y));
    }

    @Test
    public void aNearMissBesideMoveTypesTheHangulKey() {
        KeyboardLayout nrg = KeyboardLayouts.phone(KeyboardLayoutId.KO_NARATGEUL, PhoneOverlay.NONE);
        float boundary = colEdge(nrg, 2);
        float cell = colEdge(nrg, 2) - colEdge(nrg, 1);
        float y = nrg.rowEdge(1, H) + 10;
        assertEquals("touch.naratgeul.rieul", at(nrg, boundary - cell * 0.2f, y));
        assertEquals("touch.phone.overlay.nav", at(nrg, boundary - cell * 0.6f, y));
    }

    @Test
    public void backspaceKeepsItsWholeCellAboveTheSpaceBar() {
        // It used to give its lower third to the space bar, on the reasoning that a stray ⌫ costs
        // more than a stray letter. But the key below ⌫ on the 12-key pages is the space bar, and
        // a space is not a letter: pressing backspace in a hurry typed a space, and the key could
        // not be relied on at all (owner's report, 2026-09-16). A costly key keeps its cell where
        // the neighbour is the space bar or Enter.
        KeyboardLayout cji = KeyboardLayouts.phone(KeyboardLayoutId.KO_CHEONJIIN, PhoneOverlay.NONE);
        float x = W - 10;
        float rowOneTop = cji.rowEdge(1, H);
        float rowHeight = cji.rowEdge(1, H) - cji.rowEdge(0, H);
        assertEquals("touch.edit.backspace", at(cji, x, rowOneTop - rowHeight * 0.05f));
        assertEquals("touch.edit.backspace", at(cji, x, rowOneTop - rowHeight * 0.2f));
        assertEquals("touch.edit.backspace", at(cji, x, rowOneTop - rowHeight * 0.6f));
        // The space bar begins where it is drawn, not a third of a row higher.
        assertEquals("touch.text.space", at(cji, x, rowOneTop + rowHeight * 0.1f));
    }

    @Test
    public void backspaceStillGivesItsEdgeToALetter() {
        // The measurement that put the yield there stands where the neighbour types letters: on
        // the 12-key pad ⌫ sits beside ㅏ, and a roll onto ⌫ erased the syllable.
        KeyboardLayout nrg = KeyboardLayouts.phone(KeyboardLayoutId.KO_NARATGEUL, PhoneOverlay.NONE);
        float y = nrg.rowEdge(0, H) + (nrg.rowEdge(1, H) - nrg.rowEdge(0, H)) * 0.5f;
        int index = -1;
        for (int i = 0; i < nrg.rows().get(0).size(); i++) {
            if ("touch.edit.backspace".equals(nrg.rows().get(0).get(i).stableKeyId())) {
                index = i;
            }
        }
        int start = nrg.startColumn(0, index);
        float left = colEdge(nrg, start);
        float cell = colEdge(nrg, start + nrg.rows().get(0).get(index).columnSpan()) - left;
        assertEquals("touch.naratgeul.a", at(nrg, left + cell * 0.1f, y));
        assertEquals("touch.edit.backspace", at(nrg, left + cell * 0.6f, y));
    }

    @Test
    public void theTopEdgeOfEnterIsTheSpaceBar() {
        // The other half of the same report: aiming at the space bar sent Enter. A stray Enter is
        // the most expensive miss on the board — it sends the message, or runs the command — so it
        // gives the top fifth of its cell back to the key above.
        KeyboardLayout nrg = KeyboardLayouts.phone(KeyboardLayoutId.KO_NARATGEUL, PhoneOverlay.NONE);
        float x = W - 10;
        float rowTwoTop = nrg.rowEdge(2, H);
        float rowHeight = nrg.rowEdge(2, H) - nrg.rowEdge(1, H);
        assertEquals("touch.text.space", at(nrg, x, rowTwoTop + rowHeight * 0.1f));
        assertEquals("touch.edit.enter", at(nrg, x, rowTwoTop + rowHeight * 0.5f));
        assertEquals("touch.edit.enter", at(nrg, x, rowTwoTop + rowHeight * 0.9f));
    }

    @Test
    public void theSpellingDecidesOnTheLineBetweenAConsonantAndAVowel() {
        KeyboardLayout ko = KeyboardLayouts.of(KeyboardLayoutId.KO_DUBEOLSIK, false);
        float y = ko.rowEdge(1, H) + 5;                 // ㅁㄴㅇㄹㅎ | ㅗㅓㅏㅣ
        float edge = colEdge(ko, 5);                    // ㅎ ends, ㅗ begins
        float cell = colEdge(ko, 5) - colEdge(ko, 4);
        float justInsideHieuh = edge - cell * 0.1f;
        float justInsideO = edge + cell * 0.1f;
        assertEquals("after ㅎ only a vowel can follow", "touch.ko2.o",
            at(ko, justInsideHieuh, y, JamoExpectation.Kind.VOWEL));
        assertEquals("at the start of a syllable only a consonant can", "touch.ko2.hieuh",
            at(ko, justInsideO, y, JamoExpectation.Kind.CONSONANT));
        assertEquals("with nothing expected the line is where it is drawn", "touch.ko2.hieuh",
            at(ko, justInsideHieuh, y, JamoExpectation.Kind.NONE));
        float wellInside = edge - cell * 0.5f;
        assertEquals("only the band beside the line is decided this way", "touch.ko2.hieuh",
            at(ko, wellInside, y, JamoExpectation.Kind.VOWEL));
    }

    @Test
    public void shiftGivesALittleOfItsEdgeToTheLetterBesideIt() {
        KeyboardLayout ko = KeyboardLayouts.of(KeyboardLayoutId.KO_DUBEOLSIK, false);
        float y = (ko.rowEdge(2, H) + ko.rowEdge(3, H)) / 2f;   // the middle of Shift's row
        float edge = colEdge(ko, 1);                    // Shift is column 0; ㅋ begins at 1
        float cell = colEdge(ko, 1) - colEdge(ko, 0);
        assertEquals("touch.ko2.kieuk", at(ko, edge - cell * 0.1f, y, JamoExpectation.Kind.NONE));
        assertEquals("touch.modifier.shift", at(ko, edge - cell * 0.5f, y, JamoExpectation.Kind.NONE));
    }

    @Test
    public void ordinaryKeysKeepTheirWholeCells() {
        KeyboardLayout ko = KeyboardLayouts.of(KeyboardLayoutId.KO_DUBEOLSIK, false);
        float y = ko.rowEdge(0, H) + 5;
        // ㅂ and ㅈ share an edge; neither is costly, so the edge is exactly where it is drawn.
        float edge = colEdge(ko, 1);
        assertEquals("touch.ko2.bieup", at(ko, edge - 1, y));
        assertEquals("touch.ko2.jieut", at(ko, edge + 1, y));
    }

    @Test
    public void everyPixelOfAGapBelongsToTheNearerKey() {
        // Owner's rule, 2026-11-30. Faces are drawn inset by the gap; wherever a point falls, the
        // key it resolves to is one whose face no other face is nearer than. Costly keys give their
        // edges away on purpose, so points as near to one are left to the tests of that. Where four gaps meet, the
        // cell decides: a letter beside the middle of the space bar keeps its own corner.
        int checked = 0;
        for (KeyboardLayoutId id : new KeyboardLayoutId[] {
                KeyboardLayoutId.KO_DUBEOLSIK, KeyboardLayoutId.EN_QWERTY}) {
            KeyboardLayout layout = KeyboardLayouts.of(id, false);
            for (int gap : new int[] {4, 6, 10, 40}) {
                for (int x = 0; x < W; x++) {
                    for (int y = 0; y < H; y++) {
                        int[] owner = TouchTargets.resolve(layout, W, H, x, y);
                        int[] cell = nearestFace(layout, x, y, gap);
                        float near = distance(layout, cell[0], cell[1], x, y, gap);
                        if (costlyWithin(layout, x, y, gap, near + 1.0f)
                                || offBothWays(layout, owner[0], owner[1], x, y, gap)) {
                            continue;
                        }
                        float far = distance(layout, owner[0], owner[1], x, y, gap);
                        checked++;
                        assertTrue(id + " gap " + gap + " at " + x + "," + y + ": " + far + " > " + near,
                            far <= near + 1.0f);
                    }
                }
            }
        }
        assertTrue("too few points were checked: " + checked, checked > 8 * W * H * 2 / 5);
    }

    private static boolean offBothWays(
            KeyboardLayout layout, int row, int key, float x, float y, int gap) {
        int start = layout.startColumn(row, key);
        int left = layout.columnEdge(start, W);
        int right = layout.columnEdge(start + layout.rows().get(row).get(key).columnSpan(), W);
        int top = layout.rowEdge(row, H);
        int bottom = layout.rowEdge(row + 1, H);
        int fit = KeyGapSettings.fit(gap, right - left, bottom - top);
        return (x < left + fit || x >= right - fit) && (y < top + fit || y >= bottom - fit);
    }

    private static boolean costlyWithin(
            KeyboardLayout layout, float x, float y, int gap, float reach) {
        for (int row = 0; row < layout.rows().size(); row++) {
            for (int key = 0; key < layout.rows().get(row).size(); key++) {
                if (TouchTargets.isCostly(layout.rows().get(row).get(key))
                        && distance(layout, row, key, x, y, gap) <= reach) {
                    return true;
                }
            }
        }
        return false;
    }

    private static int[] nearestFace(KeyboardLayout layout, float x, float y, int gap) {
        int[] best = null;
        float least = Float.MAX_VALUE;
        for (int row = 0; row < layout.rows().size(); row++) {
            for (int key = 0; key < layout.rows().get(row).size(); key++) {
                float d = distance(layout, row, key, x, y, gap);
                if (d < least) {
                    least = d;
                    best = new int[] {row, key};
                }
            }
        }
        return best;
    }

    /** How far a point is from a key's face, as it is drawn with this gap. */
    private static float distance(KeyboardLayout layout, int row, int key, float x, float y, int gap) {
        int start = layout.startColumn(row, key);
        int left = layout.columnEdge(start, W);
        int right = layout.columnEdge(start + layout.rows().get(row).get(key).columnSpan(), W);
        int top = layout.rowEdge(row, H);
        int bottom = layout.rowEdge(row + 1, H);
        int fit = KeyGapSettings.fit(gap, right - left, bottom - top);
        float dx = Math.max(0, Math.max(left + fit - x, x - (right - fit)));
        float dy = Math.max(0, Math.max(top + fit - y, y - (bottom - fit)));
        return (float) Math.hypot(dx, dy);
    }

    @Test
    public void noPixelOfAnyLayoutIsUnanswered() {
        for (KeyboardLayoutId id : KeyboardLayoutId.values()) {
            KeyboardLayout layout = KeyboardLayouts.of(id, false);
            for (int x = 0; x < W; x += 3) {
                for (int y = 0; y < H; y += 3) {
                    assertTrue(id + " at " + x + "," + y, TouchTargets.resolve(layout, W, H, x, y) != null);
                }
            }
        }
    }

    @Test
    public void remoteDesktopBackspaceEnterAndSpaceHaveTheSameYieldAndProtection() {
        KeyboardLayout rd = KeyboardLayouts.remoteDesktop(KeyboardLayoutId.KO_DUBEOLSIK, false);
        assertTrue(TouchTargets.isCostly(rd.findById("touch.rd.backspace")));
        assertTrue(TouchTargets.isEnter(rd.findById("touch.rd.enter")));
        assertTrue(TouchTargets.isStructural(rd.findById("touch.rd.space")));
        assertTrue(TouchTargets.isStructural(rd.findById("touch.rd.enter")));
    }
}
