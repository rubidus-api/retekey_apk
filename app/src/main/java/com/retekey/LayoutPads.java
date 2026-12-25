package com.retekey;

import static com.retekey.LayoutKeys.COLUMNS;
import static com.retekey.LayoutKeys.backspaceKey;
import static com.retekey.LayoutKeys.digit;
import static com.retekey.LayoutKeys.enterKey;
import static com.retekey.LayoutKeys.letterPeriodKey;
import static com.retekey.LayoutKeys.rawKey;
import static com.retekey.LayoutKeys.shiftKey;
import static com.retekey.PhoneLayouts.overlayPadCell;
import static com.retekey.PhoneLayouts.phoneBottomPageKeys;
import static com.retekey.PhoneLayouts.phoneGap;
import static com.retekey.PhoneLayouts.phoneRow;
import static com.retekey.PhoneLayouts.phoneSpaceKey;

import java.util.ArrayList;
import java.util.List;
import com.retekey.core.RawKey;

/** The three-by-three pad that is digits, arrows or function keys, wherever a page shows one. */
final class LayoutPads {
    private LayoutPads() {
    }

    // The keypad occupies columns 6-8; column 9 is the 0 / Enter / Backspace strip.
    private static final String[] DIGIT_CELLS = {"7", "8", "9", "4", "5", "6", "1", "2", "3"};

    private static final String[] ARROW_CELLS = {
        "Home", "↑", "PgUp", "←", "Ins", "→", "End", "↓", "PgDn"
    };

    private static final RawKey[] ARROW_KEYS = {
        RawKey.HOME, RawKey.UP, RawKey.PAGE_UP,
        RawKey.LEFT, RawKey.INSERT, RawKey.RIGHT,
        RawKey.END, RawKey.DOWN, RawKey.PAGE_DOWN
    };

    private static final String[] FUNCTION_CELLS = {
        "F7", "F8", "F9", "F4", "F5", "F6", "F1", "F2", "F3"
    };

    private static final RawKey[] FUNCTION_KEYS = {
        RawKey.F7, RawKey.F8, RawKey.F9,
        RawKey.F4, RawKey.F5, RawKey.F6,
        RawKey.F1, RawKey.F2, RawKey.F3
    };

    /**
     * The keypad and the cursor cluster as layouts in their own right, on 나랏글's frame.
     *
     * <p>They exist as overlays already — a toggle in a Hangul pad's left column swaps the twelve
     * cells and swaps back — which is right for a glance at the arrows mid-word and wrong for
     * sitting in a number pad for a while: an overlay is reachable only from a Hangul pad, and it
     * is a mode on top of a layout rather than a layout. These are stops on the globe key, off
     * unless the user turns them on.
     */
    /**
     * The Keypad and Arrows pages. The cell beside Meta is Shift, the way it is on the left of a
     * letter page: a tap is one Shift for the next key — Shift+arrow selects — and a hold keeps it
     * down until it is pressed again.
     */
    static KeyboardLayout padLayout(KeyboardLayoutId id, boolean digits, boolean shifted) {
        List<List<SoftwareKeySpec>> rows = new ArrayList<>(4);
        rows.add(phoneRow(0, phoneGap("pad0", 1),
            padLayoutCell(digits, 0), padLayoutCell(digits, 1), padLayoutCell(digits, 2),
            backspaceKey().withColumnSpan(2)));
        rows.add(phoneRow(1, phoneGap("pad1", 1),
            padLayoutCell(digits, 3), padLayoutCell(digits, 4), padLayoutCell(digits, 5),
            phoneSpaceKey()));
        rows.add(phoneRow(2, shiftKey(shifted),
            padLayoutCell(digits, 6), padLayoutCell(digits, 7), padLayoutCell(digits, 8),
            letterPeriodKey(),
            enterKey()));
        List<SoftwareKeySpec> bottom = phoneRow(3, phoneGap("pad3", 1),
            padLayoutCell(digits, 9), padLayoutCell(digits, 10), padLayoutCell(digits, 11));
        bottom.addAll(phoneBottomPageKeys());
        rows.add(bottom);
        return KeyboardLayout.of(id, shifted, COLUMNS, rows);
    }

    /**
     * One cell of those two layouts. The keypad's digits type with a tap and hold the same
     * calculator character the Hangul pads hold in that place, so a hold means the same thing
     * wherever the user is; the cursor cluster is the one the overlay already draws, so the two
     * can never disagree about where ← is.
     */
    private static SoftwareKeySpec padLayoutCell(boolean digits, int cell) {
        return digits ? keypadCell(cell) : overlayPadCell(PhoneOverlay.NAV, cell);
    }

    /**
     * One keypad cell: the digit on a tap and the calculator character on a hold.
     *
     * <p>There is one of these rather than two. The 123 overlay and the Keypad layout are the same
     * pad reached two ways, and a cell that held nothing under the overlay while its twin held `+`
     * was a difference with no reason behind it.
     */
    static SoftwareKeySpec keypadCell(int cell) {
        return digit("pad.num." + cell, PadHolds.digit(cell))
            .withColumnSpan(2)
            .withLongPress(PadHolds.symbol(cell));
    }

    /** A pad cell: the Hangul key, unless an overlay has taken the pad over. */
    static SoftwareKeySpec padCell(
            PhoneOverlay overlay, int cell, SoftwareKeySpec letters) {
        return overlay == PhoneOverlay.NONE ? letters : overlayPadCell(overlay, cell);
    }

    /**
     * The cell beside space on the pad page. It used to be a way back to the letters, which the
     * layout key beside it already does; it now finishes each mode's own keypad — the zero the
     * digits are missing, the tenth function key, the forward delete the arrows want.
     */
    static SoftwareKeySpec padLayerCell(NumpadMode mode) {
        switch (mode) {
            case FUNCTIONS:
                return rawKey("pad.f10", "F10", RawKey.F10);
            case ARROWS:
                return rawKey("pad.del", "Del", RawKey.FORWARD_DELETE);
            default:
                return digit("pad.0", "0");
        }
    }

    /** One keypad cell: a digit, or an arrow when Num is on. */
    static SoftwareKeySpec padCell(NumpadMode mode, int cell) {
        if (mode == NumpadMode.ARROWS) {
            return rawKey("arrow." + cell, ARROW_CELLS[cell], ARROW_KEYS[cell]);
        }
        return digit("num." + DIGIT_CELLS[cell], DIGIT_CELLS[cell]);
    }

    static SoftwareKeySpec fnRawKey(int cell) {
        return rawKey("fn." + cell, FUNCTION_CELLS[cell], FUNCTION_KEYS[cell]);
    }
}
