package com.retekey;

import android.content.Context;
import android.graphics.Rect;
import android.view.View;
import android.view.ViewGroup;

/**
 * A panel with the keyboard. The keyboard is there as it is docked — action bar included, when the
 * user has one: opening a panel must not take it away.
 *
 * <p>How much of the screen the two take together is the {@link Fit}. An app is resized to what
 * they leave it, so a panel no taller than it needs to be is what lets the app be read behind it
 * (issue #8).
 */
final class PanelFrame extends ViewGroup implements BottomReserving {
    enum Fit {
        /** As tall as its contents, above the keyboard: the Hanja and phonetic candidates. */
        CONTENT,
        /** Everything {@link PanelHeight} allows above the keyboard. */
        TALL,
        /** A strip above the keyboard, for a panel that is typed into. */
        STRIP,
        /** In the keys' own place, so the window does not grow at all; the list scrolls. */
        OVER_KEYS
    }

    private final View panel;
    private final View keyboard;
    /** The keys inside {@link #keyboard}, which OVER_KEYS covers; the bar beside them stays. */
    private final View keys;
    private final Fit fit;
    private final Rect keysPlace = new Rect();
    private boolean overKeys;
    private int bottomReserved;

    @Override
    public void setBottomReserved(int px) {
        if (px == bottomReserved) {
            return;
        }
        bottomReserved = px;
        requestLayout();
    }

    PanelFrame(Context context, View panel, View keyboard, View keys, Fit fit) {
        super(context);
        this.panel = panel;
        this.keyboard = keyboard;
        this.keys = keys;
        this.fit = fit;
        // No background: the bar and the keyboard each paint their own, and a colour here would
        // sit behind a floating panel and cancel the translucency it exists for.
        addView(keyboard);
        addView(panel);
    }

    View panel() {
        return panel;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        // The window is what the screen leaves an input method: the band the system draws at the
        // top is not ours to write in, and asking for it put the top of the panel underneath the
        // status bar and made some apps drop the keyboard the moment it opened (issue #8).
        int maxHeight = PanelHeight.forPanel(getResources().getDisplayMetrics().heightPixels,
            PanelHeight.topInset(this), bottomReserved);
        if (MeasureSpec.getMode(heightMeasureSpec) != MeasureSpec.UNSPECIFIED) {
            maxHeight = PanelHeight.clampToSpec(maxHeight, MeasureSpec.getSize(heightMeasureSpec));
        }
        int width = MeasureSpec.getSize(widthMeasureSpec);
        int exactWidth = MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY);
        keyboard.measure(exactWidth, MeasureSpec.makeMeasureSpec(maxHeight, MeasureSpec.AT_MOST));
        int keyboardHeight = keyboard.getMeasuredHeight();
        float density = getResources().getDisplayMetrics().density;
        int strip = Math.round(PanelHeight.STRIP_DP * density);

        overKeys = fit == Fit.OVER_KEYS && PanelHeight.fitsOverKeys(keys.getMeasuredHeight(), density);
        if (overKeys) {
            panel.measure(
                MeasureSpec.makeMeasureSpec(keys.getMeasuredWidth(), MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(keys.getMeasuredHeight(), MeasureSpec.EXACTLY));
            setMeasuredDimension(width, keyboardHeight);
            return;
        }
        int room = Math.max(0, maxHeight - keyboardHeight);
        int panelSpec = fit == Fit.CONTENT
            ? MeasureSpec.makeMeasureSpec(room, MeasureSpec.AT_MOST)
            : MeasureSpec.makeMeasureSpec(
                fit == Fit.TALL ? room : Math.min(room, strip), MeasureSpec.EXACTLY);
        panel.measure(exactWidth, panelSpec);
        setMeasuredDimension(width, panel.getMeasuredHeight() + keyboardHeight);
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        int above = overKeys ? 0 : panel.getMeasuredHeight();
        keyboard.layout(0, above, keyboard.getMeasuredWidth(), above + keyboard.getMeasuredHeight());
        // Covered keys are not merely hidden from the eye: invisible, they take no touch and offer
        // nothing to a screen reader, while still holding the height the panel stands in.
        if (fit == Fit.OVER_KEYS) {
            keys.setVisibility(overKeys ? INVISIBLE : VISIBLE);
        }
        if (overKeys) {
            keysPlace.set(0, 0, keys.getWidth(), keys.getHeight());
            offsetDescendantRectToMyCoords(keys, keysPlace);
            panel.layout(keysPlace.left, keysPlace.top, keysPlace.right, keysPlace.bottom);
            return;
        }
        panel.layout(0, 0, panel.getMeasuredWidth(), above);
    }
}
