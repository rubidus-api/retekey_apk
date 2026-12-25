package com.retekey;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** The strip a held key raises: out from under the finger, and towards the side with room. */
public final class HoldPickerTest {
    private static final int COLUMNS = 10;

    @Test
    public void aMiddleKeyPutsItsCandidatesOnTheRowAboveRunningRight() {
        HoldPicker picker = HoldPicker.place(COLUMNS, 2, 4, 1, 4);
        assertEquals(1, picker.stripRow);
        assertEquals(4, picker.stripStart);
        assertEquals(+1, picker.direction);
        assertEquals(4, picker.columnOf(0));
        assertEquals(7, picker.columnOf(3));
    }

    @Test
    public void aKeyAtTheRightEdgeRunsLeftInstead() {
        // Column 9, four candidates: the right has one column of room, the left has ten.
        HoldPicker picker = HoldPicker.place(COLUMNS, 1, 9, 1, 4);
        assertEquals(0, picker.stripRow);
        assertEquals(9, picker.stripStart);
        assertEquals(-1, picker.direction);
        assertEquals(6, picker.columnOf(3));
    }

    @Test
    public void aKeyAtTheLeftEdgeRunsRight() {
        HoldPicker picker = HoldPicker.place(COLUMNS, 2, 0, 1, 5);
        assertEquals(0, picker.stripStart);
        assertEquals(+1, picker.direction);
    }

    @Test
    public void aTopRowKeyStaysOnItsRowButStartsBesideTheFinger() {
        HoldPicker left = HoldPicker.place(COLUMNS, 0, 2, 1, 3);
        assertEquals(0, left.stripRow);
        assertEquals("starts one column to the right of the key", 3, left.stripStart);
        assertEquals(+1, left.direction);

        HoldPicker right = HoldPicker.place(COLUMNS, 0, 9, 1, 3);
        assertEquals("starts one column to the left of the key", 8, right.stripStart);
        assertEquals(-1, right.direction);
    }

    @Test
    public void aWideKeyAnchorsAtItsOwnEdge() {
        // Space-like key spanning columns 4-6 on the bottom row: above it, candidate 0 over its
        // left edge running right; if it had to run left, from its right edge.
        HoldPicker picker = HoldPicker.place(COLUMNS, 3, 4, 3, 3);
        assertEquals(4, picker.stripStart);
        assertEquals(+1, picker.direction);
        HoldPicker crowded = HoldPicker.place(COLUMNS, 3, 4, 3, 7);
        assertEquals("right has 6, left has 7: left from the key's right edge",
            6, crowded.stripStart);
        assertEquals(-1, crowded.direction);
        assertEquals(0, crowded.columnOf(6));
    }

    @Test
    public void whenNeitherSideHasRoomTheStripSlidesInsideTheRoomierSide() {
        // Column 5, eight candidates: right room 5, left room 6 -> runs left, must end at column 0.
        HoldPicker picker = HoldPicker.place(COLUMNS, 2, 5, 1, 8);
        assertEquals(-1, picker.direction);
        assertEquals(7, picker.stripStart);
        assertEquals(0, picker.columnOf(7));
        // Column 4, eight candidates: right room 6, left room 5 -> runs right, starts at column 2.
        HoldPicker other = HoldPicker.place(COLUMNS, 2, 4, 1, 8);
        assertEquals(+1, other.direction);
        assertEquals(2, other.stripStart);
        assertEquals(9, other.columnOf(7));
    }

    @Test
    public void moreCandidatesThanColumnsAreCutToTheColumns() {
        HoldPicker picker = HoldPicker.place(COLUMNS, 2, 4, 1, 14);
        assertEquals(COLUMNS, picker.count);
    }

    @Test
    public void theFingerSelectsByTheColumnItIsOver() {
        HoldPicker picker = HoldPicker.place(COLUMNS, 2, 4, 1, 4); // columns 4..7, running right
        assertEquals("not moved: the first", 0, picker.indexAt(9, false));
        assertEquals(0, picker.indexAt(4, true));
        assertEquals(2, picker.indexAt(6, true));
        assertEquals("past the far end: the last", 3, picker.indexAt(9, true));
        assertEquals("behind the near end: the first", 0, picker.indexAt(1, true));

        HoldPicker leftward = HoldPicker.place(COLUMNS, 1, 9, 1, 4); // columns 9..6, running left
        assertEquals(1, leftward.indexAt(8, true));
        assertEquals(3, leftward.indexAt(0, true));
    }

    @Test(expected = IllegalArgumentException.class)
    public void aPickerWithNothingToPickIsAMistake() {
        HoldPicker.place(COLUMNS, 1, 1, 1, 0);
    }

    @Test
    public void numberRowMovesFirstLetterRowDownSoHoldsLandOnRowZero() {
        KeyboardLayout en = KeyboardLayouts.of(KeyboardLayoutId.EN_QWERTY, false, true);
        assertEquals(5, en.rows().size());
        assertEquals("1", en.rows().get(0).get(0).label());
        assertEquals("q", en.rows().get(1).get(0).label());
        assertEquals("p", en.rows().get(1).get(9).label());
        // With the numbers row shown, redundant ASCII digit holds on row 1 are stripped while
        // non-digit holds on row 2 (a -> "!") remain.
        assertEquals(java.util.Arrays.asList("!"), en.rows().get(0).get(0).longPressTexts());
        assertEquals(false, en.rows().get(1).get(0).hasLongPress());
        assertEquals(false, en.rows().get(1).get(9).hasLongPress());
        assertEquals(java.util.Arrays.asList("!"), en.rows().get(2).get(0).longPressTexts());

        HoldPicker fromA = placeOn(en, 2, 0, en.rows().get(2).get(0).longPressTexts().size());
        assertEquals(1, fromA.stripRow);
        assertEquals(0, fromA.stripStart);
        assertEquals(+1, fromA.direction);

        // Placement geometry from row 1 still targets row 0 above the finger (e.g., previews or
        // multi-candidate user keys), and row 0 digits open beside the finger.
        HoldPicker fromQ = placeOn(en, 1, 0, 4);
        assertEquals(0, fromQ.stripRow);
        assertEquals(0, fromQ.stripStart);
        assertEquals(+1, fromQ.direction);
        assertEquals(3, fromQ.columnOf(3));

        HoldPicker fromP = placeOn(en, 1, 9, 4);
        assertEquals(0, fromP.stripRow);
        assertEquals(9, fromP.stripStart);
        assertEquals(-1, fromP.direction);
        assertEquals(6, fromP.columnOf(3));

        // Top-row digits stay on row 0 and open beside the held finger.
        HoldPicker fromOne = placeOn(en, 0, 0, 3);
        assertEquals(0, fromOne.stripRow);
        assertEquals(1, fromOne.stripStart);
        assertEquals(+1, fromOne.direction);

        HoldPicker fromZero = placeOn(en, 0, 9, 3);
        assertEquals(0, fromZero.stripRow);
        assertEquals(8, fromZero.stripStart);
        assertEquals(-1, fromZero.direction);
    }

    @Test
    public void sixRowLayoutsWithNumberRowPlaceStripsOnTheRowAbove() {
        KeyboardLayout th = KeyboardLayouts.of(KeyboardLayoutId.TH_KEDMANEE, false, true);
        assertEquals(6, th.rows().size());
        assertEquals("1", th.rows().get(0).get(0).label());
        assertEquals("บ", th.rows().get(1).get(0).label());
        assertEquals("ช", th.rows().get(1).get(9).label());
        assertEquals("ผ", th.rows().get(4).get(0).label());
        // Native Thai digit holds (๑–๐) are preserved and land on row 0 above row 1.
        assertEquals(java.util.Arrays.asList("!"), th.rows().get(0).get(0).longPressTexts());
        assertEquals(java.util.Arrays.asList("๑"), th.rows().get(1).get(0).longPressTexts());
        assertEquals(java.util.Arrays.asList("๐"), th.rows().get(1).get(9).longPressTexts());

        HoldPicker thRow1 = placeOn(th, 1, 0, th.rows().get(1).get(0).longPressTexts().size());
        assertEquals(0, thRow1.stripRow);
        assertEquals(0, thRow1.stripStart);
        assertEquals(+1, thRow1.direction);

        HoldPicker thRow1Right = placeOn(th, 1, 9, th.rows().get(1).get(9).longPressTexts().size());
        assertEquals(0, thRow1Right.stripRow);
        assertEquals(9, thRow1Right.stripStart);
        // A single candidate fits in column 9 itself (roomRight = 1 >= count).
        assertEquals(+1, thRow1Right.direction);

        HoldPicker thRow4 = placeOn(th, 4, 0, 4);
        assertEquals(3, thRow4.stripRow);
        assertEquals(0, thRow4.stripStart);
        assertEquals(+1, thRow4.direction);

        HoldPicker thDigit = placeOn(th, 0, 0, 3);
        assertEquals(0, thDigit.stripRow);
        assertEquals(1, thDigit.stripStart);
        assertEquals(+1, thDigit.direction);

        KeyboardLayout ru = KeyboardLayouts.of(KeyboardLayoutId.RU_JCUKEN, false, true);
        assertEquals(6, ru.rows().size());
        assertEquals("й", ru.rows().get(1).get(0).label());
        assertEquals("з", ru.rows().get(1).get(9).label());
        assertEquals(".", ru.rows().get(3).get(8).label());
        assertEquals("—", ru.rows().get(4).get(9).label());
        // Russian ASCII digit holds on row 1 are stripped; flicks and period comma remain.
        assertEquals(java.util.Arrays.asList("!"), ru.rows().get(0).get(0).longPressTexts());
        assertEquals(false, ru.rows().get(1).get(0).hasLongPress());
        assertEquals(false, ru.rows().get(1).get(9).hasLongPress());
        assertEquals(true, ru.rows().get(1).get(4).hasFlicks());
        assertEquals(java.util.Arrays.asList(","), ru.rows().get(3).get(8).longPressTexts());

        HoldPicker ruPeriod = placeOn(ru, 3, 8, ru.rows().get(3).get(8).longPressTexts().size());
        assertEquals(2, ruPeriod.stripRow);
        assertEquals(8, ruPeriod.stripStart);
        assertEquals(+1, ruPeriod.direction);

        HoldPicker ruRow1Left = placeOn(ru, 1, 0, 4);
        assertEquals(0, ruRow1Left.stripRow);
        assertEquals(0, ruRow1Left.stripStart);
        assertEquals(+1, ruRow1Left.direction);

        HoldPicker ruRow1Right = placeOn(ru, 1, 9, 4);
        assertEquals(0, ruRow1Right.stripRow);
        assertEquals(9, ruRow1Right.stripStart);
        assertEquals(-1, ruRow1Right.direction);

        HoldPicker ruRow4Right = placeOn(ru, 4, 9, 4);
        assertEquals(3, ruRow4Right.stripRow);
        assertEquals(9, ruRow4Right.stripStart);
        assertEquals(-1, ruRow4Right.direction);
    }

    private static HoldPicker placeOn(KeyboardLayout layout, int row, int keyIndex, int count) {
        SoftwareKeySpec key = layout.rows().get(row).get(keyIndex);
        return HoldPicker.place(
            layout.columns(), row, layout.startColumn(row, keyIndex), key.columnSpan(), count);
    }
}
