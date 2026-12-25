package com.retekey;

import java.util.Arrays;

/**
 * What holding each number of the numbers row does: one setting for the row — its symbol, or the
 * number again and again — and for any number that should differ, its own.
 *
 * <p>Android-free and immutable.
 */
final class NumberRowHolds {
    static final int COUNT = 10;
    static final NumberRowHolds DEFAULTS =
        new NumberRowHolds(NumberRowHold.SYMBOL, new NumberRowHold[COUNT]);

    private final NumberRowHold row;
    /** Each number's own hold in the row's order (1–9, 0), null where it follows the row. */
    private final NumberRowHold[] own;

    private NumberRowHolds(NumberRowHold row, NumberRowHold[] own) {
        this.row = row;
        this.own = own;
    }

    static NumberRowHolds parse(String storedRow, String[] storedOwn) {
        NumberRowHold[] own = new NumberRowHold[COUNT];
        for (int i = 0; storedOwn != null && i < Math.min(COUNT, storedOwn.length); i++) {
            own[i] = NumberRowHold.parse(storedOwn[i]);
        }
        return new NumberRowHolds(NumberRowHold.REPEAT.stored().equals(storedRow)
            ? NumberRowHold.REPEAT : NumberRowHold.SYMBOL, own);
    }

    /** The row's setting: {@link NumberRowHold#SYMBOL} or {@link NumberRowHold#REPEAT}. */
    NumberRowHold row() {
        return row;
    }

    /** The number's own hold, or null where it follows the row. */
    NumberRowHold own(int index) {
        return own[index];
    }

    /** What holding the number does. */
    NumberRowHold at(int index) {
        return own[index] == null ? row : own[index];
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof NumberRowHolds
            && row.equals(((NumberRowHolds) other).row)
            && Arrays.equals(own, ((NumberRowHolds) other).own);
    }

    @Override
    public int hashCode() {
        return 31 * row.hashCode() + Arrays.hashCode(own);
    }
}
