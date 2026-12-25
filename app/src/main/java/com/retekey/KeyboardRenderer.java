package com.retekey;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.os.Build;
import java.util.List;
import com.retekey.core.CheonjiinInterpreter;
import com.retekey.core.ControlKey;

/**
 * Draws the keyboard: the keys once into a bitmap that is kept until the page changes, and over it
 * what a finger raises — the press shade, the flick guide, the strip a hold offers and the echo box.
 *
 * <p>What is pressed, latched or shown is the view's; this only reads it.
 */
final class KeyboardRenderer {
    private final ReteKeyboardView view;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final android.graphics.RectF scratchRect = new android.graphics.RectF();
    private final Path spaceMarkPath = new Path();
    private static final float KEY_RADIUS_DP = 5.0f;
    private static final float KEY_SHADOW_DP = 2.0f;

    /** The gap on each side of a key that the keyboard always had, which labels are sized for. */
    private final int baseKeyGapPx;

    /** The gap while this orientation's setting is untouched ({@link KeyGapSettings}). */
    private int usualKeyGapPx;

    /** The gap this orientation is set to, in percent of one cell, or {@code UNSET}. */
    private int keyGapPercent = KeyGapSettings.UNSET;
    private final int keyRadiusPx;
    private final int keyShadowPx;
    private static final float FLASH_MAX_ALPHA = 150.0f;

    // The unpressed keyboard is rendered once into this bitmap and reused until the layout changes.
    private Bitmap baseBitmap;
    private String baseSignature;

    // Colours resolved to the current light/dark (and Material You) theme; refreshed on rebuild.
    private KeyboardPalette palette;

    /** The stored theme mode and monochrome switch, as of the last {@link #reloadPreferences}. */
    private String themeSignature = "";

    KeyboardRenderer(ReteKeyboardView view) {
        this.view = view;
        float density = view.getResources().getDisplayMetrics().density;
        baseKeyGapPx = KeyGapSettings.usualPx(KeyGapSettings.LEGACY_DEFAULT_PERCENT, density);
        keyRadiusPx = Math.round(KEY_RADIUS_DP * density);
        keyShadowPx = Math.round(KEY_SHADOW_DP * density);
        palette = KeyboardPalette.resolve(view.getContext());
        loadKeyGap();
    }

    /** One frame: the kept keys, then whatever the fingers have raised over them. */
    void draw(Canvas canvas, int width, int height) {
        ensureBaseBitmap(width, height);
        canvas.drawBitmap(baseBitmap, 0.0f, 0.0f, null);
        drawPressFeedback(canvas, width, height);
        drawFlickGuides(canvas, width, height);
        drawHoldPickers(canvas, width, height);
        drawFlash(canvas, width, height);
        drawEchoBox(canvas, width, height);
    }

    /** Frees the kept keys while the view is off screen; the next frame draws them again. */
    void letGoOfBitmap() {
        if (baseBitmap != null) {
            baseBitmap.recycle();
            baseBitmap = null;
        }
    }

    void reloadPreferences() {
        themeSignature = ScreenTheme.mode(view.getContext()) + "|"
            + ScreenTheme.monochrome(view.getContext());
        loadKeyGap();
    }

    /**
     * The keystroke blink: the gaps between the keys light up, and the keys themselves do not, so
     * the grid flashes as a lattice around what you are reading rather than washing over it.
     */
    private void drawFlash(Canvas canvas, int width, int height) {
        if (!view.flashing) {
            return;
        }
        int tint = palette.keyAccent;
        paint.setColor(Color.argb(
            Math.round(view.feedback.visualIntensity() * FLASH_MAX_ALPHA),
            Color.red(tint), Color.green(tint), Color.blue(tint)));
        KeyboardLayout layout = view.layout();
        List<List<SoftwareKeySpec>> rows = layout.rows();
        int saved = canvas.save();
        for (int rowIndex = 0; rowIndex < rows.size(); rowIndex++) {
            List<SoftwareKeySpec> keys = rows.get(rowIndex);
            int top = layout.rowEdge(rowIndex, height);
            int bottom = layout.rowEdge(rowIndex + 1, height);
            for (int keyIndex = 0; keyIndex < keys.size(); keyIndex++) {
                SoftwareKeySpec key = keys.get(keyIndex);
                int startColumn = layout.startColumn(rowIndex, keyIndex);
                int left = layout.columnEdge(startColumn, width);
                int right = layout.columnEdge(startColumn + key.columnSpan(), width);
                // Cut each key face out of the wash; what is left is exactly the gaps.
                int gap = gapFor(left, top, right, bottom);
                Compat.clipOut(canvas, left + gap, top + gap, right - gap, bottom - gap);
            }
        }
        canvas.drawRect(0.0f, 0.0f, width, height, paint);
        canvas.restoreToCount(saved);
    }

    /**
     * Shows the character that was just typed, large and in a box over the keyboard, for as long as
     * the blink lasts. A finger covers the key it pressed; this puts the result somewhere it can
     * actually be read.
     */
    private void drawEchoBox(Canvas canvas, int width, int height) {
        if (!view.flashing || view.flashLabel == null || !view.echoBoxEnabled) {
            return;
        }
        float boxHeight = Math.min(height * 0.38f, dp(72));
        float textSize = boxHeight * 0.62f;
        paint.setTextSize(textSize);
        paint.setTextAlign(Paint.Align.CENTER);
        float boxWidth = Math.max(boxHeight, paint.measureText(view.flashLabel) + dp(28));
        float centerX = width * 0.5f;
        // Along the top edge, away from the rows the hand is usually over.
        float top = dp(6);
        float left = centerX - boxWidth * 0.5f;
        float radius = dp(10);

        int face = view.flashFromChoice ? palette.choiceAccent : palette.keyAccent;
        paint.setColor(EchoBoxSettings.withOpacity(face, view.echoBoxOpacity));
        Compat.drawRoundRect(
            canvas, scratchRect, left, top, left + boxWidth, top + boxHeight, radius, paint);
        paint.setColor(EchoBoxSettings.inkWithOpacity(palette.inkOn(face), view.echoBoxOpacity));
        canvas.drawText(
            view.flashLabel, centerX, top + boxHeight * 0.5f - (paint.descent() + paint.ascent()) / 2.0f,
            paint);
    }

    private int dp(int value) {
        return Math.round(value * view.getResources().getDisplayMetrics().density);
    }

    /** Tints each held key for a colour-change press feedback, one per finger on the keyboard. */
    private void drawPressFeedback(Canvas canvas, int width, int height) {
        if (view.touches.size() == 0 || view.feedback.visualIntensity() <= 0.0f || view.still) {
            return;
        }
        KeyboardLayout layout = view.layout();
        String grid = view.gridSignature();
        for (int i = 0; i < view.touches.size(); i++) {
            ReteKeyboardView.Touch touch = view.touches.valueAt(i);
            if (!touch.grid.equals(grid) || touch.row >= layout.rows().size()) {
                continue;
            }
            List<SoftwareKeySpec> row = layout.rows().get(touch.row);
            if (touch.key >= row.size()) {
                continue;
            }
            SoftwareKeySpec key = row.get(touch.key);
            int top = layout.rowEdge(touch.row, height);
            int bottom = layout.rowEdge(touch.row + 1, height);
            int startColumn = layout.startColumn(touch.row, touch.key);
            int left = layout.columnEdge(startColumn, width);
            int right = layout.columnEdge(startColumn + key.columnSpan(), width);
            // Redraw the whole key in its pressed shade: the face lifts toward white and a little
            // toward the accent, and the label is painted again on top of it, so the key reads as
            // brighter rather than as covered over.
            drawKey(canvas, key, left, top, right, bottom,
                KeyPressTint.pressed(keyFillColor(key), palette.pressTint));
        }
    }

    /**
     * The guide a held 천지인 key raises: the four letters around it and, in the middle, the digit
     * it holds. The way the finger has gone is lit, so what will be typed on release is the one
     * under it — and a quick drag shows the same thing with its choice already made.
     */
    private void drawFlickGuides(Canvas canvas, int width, int height) {
        KeyboardLayout layout = view.layout();
        String grid = view.gridSignature();
        for (int i = 0; i < view.touches.size(); i++) {
            ReteKeyboardView.Touch touch = view.touches.valueAt(i);
            if (!touch.guideOpen || !touch.grid.equals(grid)
                    || touch.row >= layout.rows().size()) {
                continue;
            }
            List<SoftwareKeySpec> row = layout.rows().get(touch.row);
            if (touch.key >= row.size()) {
                continue;
            }
            SoftwareKeySpec key = row.get(touch.key);
            CheonjiinInterpreter.Key phoneKey = ReteKeyboardView.phoneKeyOf(key);
            KanaFlick.Key kanaKey = KanaFlick.of(key);
            if (phoneKey == null && kanaKey == null && !key.hasFlicks()) {
                continue;
            }
            int startColumn = layout.startColumn(touch.row, touch.key);
            float cellLeft = layout.columnEdge(startColumn, width);
            float cellRight = layout.columnEdge(startColumn + key.columnSpan(), width);
            float cellTop = layout.rowEdge(touch.row, height);
            float cellBottom = layout.rowEdge(touch.row + 1, height);
            float box = Math.min(cellRight - cellLeft, cellBottom - cellTop) * 0.78f;
            float step = box * 1.04f;
            // Centred on the key, then nudged back inside the keyboard when it would hang off.
            float centreX = Math.min(Math.max((cellLeft + cellRight) * 0.5f, step + box * 0.5f),
                width - step - box * 0.5f);
            float centreY = Math.min(Math.max((cellTop + cellBottom) * 0.5f, step + box * 0.5f),
                height - step - box * 0.5f);

            drawGuideCell(canvas, centreX, centreY, box,
                KeyHoldPolicy.guideCentre(key),
                touch.guideDirection == null);
            drawGuideCell(canvas, centreX - step, centreY, box,
                guideLabel(key, phoneKey, kanaKey, CheonjiinInterpreter.Flick.LEFT),
                touch.guideDirection == CheonjiinInterpreter.Flick.LEFT);
            drawGuideCell(canvas, centreX + step, centreY, box,
                guideLabel(key, phoneKey, kanaKey, CheonjiinInterpreter.Flick.RIGHT),
                touch.guideDirection == CheonjiinInterpreter.Flick.RIGHT);
            drawGuideCell(canvas, centreX, centreY - step, box,
                guideLabel(key, phoneKey, kanaKey, CheonjiinInterpreter.Flick.UP),
                touch.guideDirection == CheonjiinInterpreter.Flick.UP);
            drawGuideCell(canvas, centreX, centreY + step, box,
                guideLabel(key, phoneKey, kanaKey, CheonjiinInterpreter.Flick.DOWN),
                touch.guideDirection == CheonjiinInterpreter.Flick.DOWN);
        }
    }

    /**
     * The strip a held key with several alternates raises — see {@link HoldPicker} for where it
     * goes. Each candidate is drawn in its own column on the strip's row, the one under the finger
     * lit; the strip is painted over the keys there, the way the 천지인 guide is.
     */
    private void drawHoldPickers(Canvas canvas, int width, int height) {
        KeyboardLayout layout = view.layout();
        String grid = view.gridSignature();
        for (int i = 0; i < view.touches.size(); i++) {
            ReteKeyboardView.Touch touch = view.touches.valueAt(i);
            HoldPicker picker = touch.picker;
            if (picker == null || !touch.grid.equals(grid)
                    || touch.row >= layout.rows().size()) {
                continue;
            }
            List<SoftwareKeySpec> row = layout.rows().get(touch.row);
            if (touch.key >= row.size()) {
                continue;
            }
            List<String> candidates = pickerCandidates(touch, row.get(touch.key));
            float cellTop = layout.rowEdge(picker.stripRow, height);
            float cellBottom = layout.rowEdge(picker.stripRow + 1, height);
            for (int index = 0; index < picker.count && index < candidates.size(); index++) {
                int column = picker.columnOf(index);
                float cellLeft = layout.columnEdge(column, width);
                float cellRight = layout.columnEdge(column + 1, width);
                float box = Math.min(cellRight - cellLeft, cellBottom - cellTop) * 0.92f;
                drawGuideCell(canvas, (cellLeft + cellRight) * 0.5f, (cellTop + cellBottom) * 0.5f,
                    box, candidates.get(index), index == touch.pickerIndex);
            }
        }
    }

    /** What a finger's strip offers: the key's alternates, or the preview's made-up list. */
    private List<String> pickerCandidates(ReteKeyboardView.Touch touch, SoftwareKeySpec key) {
        return touch.pickerPreview != null ? touch.pickerPreview : key.longPressTexts();
    }

    /** What a guide cell shows for whichever kind of flicking key is held. */
    private static String guideLabel(SoftwareKeySpec key, CheonjiinInterpreter.Key phoneKey,
            KanaFlick.Key kanaKey, CheonjiinInterpreter.Flick direction) {
        if (key.hasFlicks()) {
            return ReteKeyboardView.visibleFlickText(key.flickText(direction));
        }
        if (kanaKey != null) {
            return KanaFlick.flick(kanaKey, direction);
        }
        return CheonjiinInterpreter.flickLabel(phoneKey, direction);
    }

    private void drawGuideCell(
            Canvas canvas, float centreX, float centreY, float box, String label, boolean aimed) {
        if (label == null) {
            return;
        }
        float half = box * 0.5f;
        float radius = box * 0.18f;
        // Choosing has its own colour: the one under the finger in it, the rest tinted with it,
        // so the strip reads as a choice being made rather than as more pressed keys.
        int fill = aimed
            ? palette.choiceAccent
            : palette.choiceSoft;
        drawKeyShape(canvas, centreX - half, centreY - half, centreX + half, centreY + half,
            radius, fill);
        paint.setColor(palette.inkOn(fill));
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTextSize(box * 0.5f);
        canvas.drawText(directionForDisplay(label), centreX,
            centreY - (paint.descent() + paint.ascent()) / 2.0f, paint);
    }

    private void ensureBaseBitmap(int width, int height) {
        String signature = layoutSignature();
        if (baseBitmap != null && signature.equals(baseSignature)
            && baseBitmap.getWidth() == width && baseBitmap.getHeight() == height) {
            return;
        }
        if (baseBitmap != null) {
            // Let go of before the new one is asked for: an allocation that fails must not leave a
            // recycled bitmap to be drawn next time (RFC-0018 L2).
            baseBitmap.recycle();
            baseBitmap = null;
        }
        // The cached keyboard is opaque — it starts with a solid background fill — so it needs no
        // alpha channel, and RGB_565 halves what the cache costs. On a tablet that is megabytes.
        baseBitmap = Bitmap.createBitmap(width, height, Bitmap.Config.RGB_565);
        palette = KeyboardPalette.resolve(view.getContext());
        Canvas cache = new Canvas(baseBitmap);
        cache.drawColor(palette.background);
        paint.setTextAlign(Paint.Align.CENTER);
        KeyboardLayout layout = view.layout();
        List<List<SoftwareKeySpec>> rows = layout.rows();
        for (int rowIndex = 0; rowIndex < rows.size(); rowIndex++) {
            List<SoftwareKeySpec> keys = rows.get(rowIndex);
            int top = layout.rowEdge(rowIndex, height);
            int bottom = layout.rowEdge(rowIndex + 1, height);
            for (int keyIndex = 0; keyIndex < keys.size(); keyIndex++) {
                SoftwareKeySpec key = keys.get(keyIndex);
                int startColumn = layout.startColumn(rowIndex, keyIndex);
                int left = layout.columnEdge(startColumn, width);
                int right = layout.columnEdge(startColumn + key.columnSpan(), width);
                drawKey(cache, key, left, top, right, bottom);
            }
        }
        baseSignature = signature;
    }

    /** Identifies what the cached bitmap depends on, so it is reused until one of these changes. */
    private String layoutSignature() {
        return view.page + "|" + view.letterLayoutId + "|" + nextLayoutCaption() + "|" + view.numpadMode
            + "|" + view.phoneOverlay + "|" + view.unicodeEntry + "|" + view.unicodePreview
            + "|" + view.remoteDesktopMode + "|" + view.remoteDesktopLayout
            + "|" + UserLayouts.revision() + "|" + (view.previewLayout != null)
            + "|" + view.modifiers.signature() + "|" + view.tabHeld + "|" + view.capsLocked + "|"
            + KeyboardPalette.isNight(view.getContext()) + "|" + themeSignature
            + "|" + keyGapPercent + "|" + usualKeyGapPx + "|" + view.numberRowEnabled
            + "|" + KeyboardLayouts.numberRowRevision();
    }

    /**
     * What the layout-walking key says: an arrow and the layout it would land you on. The layout
     * in use is already legible on the keys themselves; what the key has to answer is "and if I
     * press you?".
     *
     * <p>The answer is not the same on every page. From the letters the key walks to the next
     * layout; from the symbols, keypad or menu pages the same key is the way back, and it returns
     * the layout you left rather than advancing past it. Naming the next one there was a caption
     * for a press that never happens — the key was right and the label was wrong.
     */
    private String nextLayoutCaption() {
        if (view.remoteDesktopMode) {
            java.util.List<KeyboardLayoutId> list = view.remoteDesktopList();
            KeyboardLayoutId now = RemoteDesktopLayouts.current(list, view.remoteDesktopLayout);
            return LetterLayouts.keyCapName(view.page == ReteKeyboardView.Page.LETTERS
                    ? RemoteDesktopLayouts.next(list, now) : now)
                .toUpperCase(java.util.Locale.ROOT);
        }
        KeyboardLayoutId destination = view.page == ReteKeyboardView.Page.LETTERS
            ? LetterLayouts.next(view.letterOrder(), view.letterLayoutId)
            : view.letterLayoutId;
        // Every cap is three letters now, shown in bold capitals with no arrow (owner's choice,
        // 2026-08-29) — the weight and the case are the arrow.
        return LetterLayouts.keyCapName(destination).toUpperCase(java.util.Locale.ROOT);
    }

    /**
     * A hint or guide character, shaped in the direction of the layout it sits on. The
     * guillemets « » are bidi-mirrored characters: the glyph the user will *see in their text*
     * depends on the text's direction, so the key cap must preview them in that same direction —
     * an RTL layout's cap in an RTL context (the » that renders as « in Persian text shows « on
     * the cap too), an LTR layout's in an LTR context (French « stays «). v0.1.148 pinned
     * everything to LTR, which made the Persian caps show the opposite of what typing produces
     * (issue #4, second report, 2026-08-31). The prefix mark is zero-width and display-only —
     * the committed text is untouched.
     */
    private String directionForDisplay(String text) {
        if (text == null || text.isEmpty()) {
            return text;
        }
        return (rtlLayout(view.layout().id()) ? "\u200f" : "\u200e") + text;
    }

    /** The layouts that write right to left; their caps preview characters in that direction. */
    private static boolean rtlLayout(KeyboardLayoutId id) {
        switch (id) {
            case FA_ISIRI:
            case AR_101:
            case UR_PHONETIC:
            case HE_STANDARD:
                return true;
            default:
                return false;
        }
    }

    /** The text to paint for a key: its label, or a word when the device has no glyph for it. */
    private String labelOf(SoftwareKeySpec key) {
        if (PageLayouts.UNICODE_DISPLAY_ID.equals(key.stableKeyId())) {
            return view.unicodePreview;
        }
        if (ReteKeyboardView.LAYOUT_TOGGLE_KEY_ID.equals(key.stableKeyId())) {
            return nextLayoutCaption();
        }
        return LegacyGlyphs.label(key.label(), android.os.Build.VERSION.SDK_INT);
    }

    /** The gap this key can afford: the setting, less on a key too small to give that much. */
    private int gapFor(int left, int top, int right, int bottom) {
        return KeyGapSettings.fit(keyGapPx(), right - left, bottom - top);
    }

    /**
     * The gap on each side of a key face for the layout now showing, as set. A set percentage is
     * of one cell of this layout at this width, so a ten-column page and a five-column pad given
     * the same number get the same proportions rather than the same pixels.
     */
    int keyGapPx() {
        if (keyGapPercent == KeyGapSettings.UNSET) {
            return usualKeyGapPx;
        }
        return KeyGapSettings.sidePx(keyGapPercent, view.layout().columnEdge(1, view.getWidth()));
    }

    /** Reads the gap set for the orientation the keyboard is in, in whichever unit it was set. */
    private void loadKeyGap() {
        int percent = OrientedPrefs.getInt(
            view.prefs(), KeyGapSettings.KEY_CELL_PERCENT, view.orientation(), KeyGapSettings.UNSET);
        keyGapPercent = percent < 0 ? KeyGapSettings.UNSET : KeyGapSettings.clamp(percent);
        usualKeyGapPx = KeyGapSettings.usualPx(
            OrientedPrefs.getInt(view.prefs(), KeyGapSettings.LEGACY_KEY_PERCENT, view.orientation(),
                KeyGapSettings.LEGACY_DEFAULT_PERCENT),
            view.getResources().getDisplayMetrics().density);
    }

    /** Draws one raised, rounded key with its label and long-press hint into the cache canvas. */
    private void drawKey(Canvas canvas, SoftwareKeySpec key,
            int left, int top, int right, int bottom) {
        drawKey(canvas, key, left, top, right, bottom, keyFillColor(key));
    }

    /**
     * A key's body. Ordinarily a face raised on a darker lip just below it; in the monochrome
     * palette an outline in the ink colour round a face in the paper colour, the way an e-reader
     * draws its own keys — a lip needs a second shade, and E-Ink has few to spare.
     */
    private void drawKeyShape(Canvas canvas, float l, float t, float r, float b, float radius,
            int fill) {
        paint.setColor(palette.keyShadow);
        if (palette.outlined) {
            float edge = Math.max(1.0f, keyShadowPx * 0.5f);
            Compat.drawRoundRect(canvas, scratchRect, l, t, r, b, radius, paint);
            paint.setColor(fill);
            Compat.drawRoundRect(canvas, scratchRect, l + edge, t + edge, r - edge, b - edge,
                Math.max(0.0f, radius - edge), paint);
            return;
        }
        Compat.drawRoundRect(
            canvas, scratchRect, l, t + keyShadowPx, r, b + keyShadowPx, radius, paint);
        paint.setColor(fill);
        Compat.drawRoundRect(canvas, scratchRect, l, t, r, b, radius, paint);
    }

    /**
     * One key, in the given face colour. The colour is a parameter so a pressed key can be redrawn
     * whole — face, label and corner mark — in its brighter shade, rather than washed over with a
     * translucent sheet that takes the label down with it.
     */
    private void drawKey(Canvas canvas, SoftwareKeySpec key,
            int left, int top, int right, int bottom, int fill) {
        int gap = gapFor(left, top, right, bottom);
        float l = left + gap;
        float t = top + gap;
        float r = right - gap;
        float b = bottom - gap;
        drawKeyShape(canvas, l, t, r, b, keyRadiusPx, fill);
        // The ink follows the fill, not the theme: a held key is painted strongly enough that the
        // ordinary label colour would sink into it.
        boolean latched = ReteKeyboardView.canBeHeld(key) && view.isHeld(key);
        // The code-point strip is not a key you cannot press: it is the readout, and the one thing
        // on that pad worth reading. Muting it the way an unusable key is muted hid it.
        boolean readout = PageLayouts.UNICODE_DISPLAY_ID.equals(key.stableKeyId());
        int ink = latched
            ? palette.keyLatchedInk()
            : key.enabled() || key.isControl() || readout
                ? palette.inkOn(fill)
                : palette.keyTextMuted;
        paint.setColor(ink);
        if (isSpaceKey(key)) {
            // The space bar says what it is by its shape, the way a space bar always has. A word
            // there is both the longest label on the keyboard and the least necessary one.
            drawSpaceMark(canvas, l, t, r, b);
        } else {
            String label = labelOf(key);
            // A label is sized for its cell on the understanding that the face is the cell less
            // the gap the keyboard always had. A wider gap narrows the face, and the label is
            // given that much less in proportion, or a word would run off it (0.2.2, §15.71).
            float narrowed = 1.0f;
            int usualFace = right - left - 2 * baseKeyGapPx;
            if (gap > baseKeyGapPx && usualFace > 0) {
                narrowed = (r - l) / usualFace;
            }
            fitLabel(label, Math.round((right - left) * narrowed),
                Math.round((bottom - top) * narrowed), narrowed);
            float x = (left + right) * 0.5f;
            float y = top + (bottom - top) * 0.62f;
            boolean boldToggleCap = ReteKeyboardView.LAYOUT_TOGGLE_KEY_ID.equals(key.stableKeyId());
            if (latched || boldToggleCap) {
                // An outline around the label, in the face's own strong ink: a held key is the one
                // state that has to carry across a glance, and the weight says so before the
                // colour does. The layout key's three-letter cap borrows the weight in place of
                // its dropped ">".
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(Math.max(1.5f, (bottom - top) * 0.018f));
                paint.setColor(palette.inkOn(fill));
                canvas.drawText(label, x, y, paint);
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(ink);
            }
            canvas.drawText(label, x, y, paint);
        }
        if (key.hasLongPress() || key.hasLongPressHint()) {
            // What a long press reaches, in small text in the top-right of the key's own face:
            // the alternate character for a key that types one, or a letter naming the page for a
            // key that opens one. Inset from the face, not from the cell — drawn against the cell
            // it sat on the very edge and read as if it had slipped out of the key. A key with
            // several alternates shows its first — the one a still hold types — and a dot in the
            // bottom-right corner saying there are more along the strip.
            String corner = directionForDisplay(key.hasLongPressHint()
                ? key.longPressHint()
                : key.longPressTexts().get(0));
            // A word, as a held number can carry, is smaller: it reaches over the label's middle.
            float hint = (bottom - top) * (corner.length() > 2 ? 0.15f : 0.20f);
            float inset = hint * 0.45f;
            paint.setColor(palette.hintOn(fill));
            paint.setTextSize(hint);
            paint.setTextAlign(Paint.Align.RIGHT);
            canvas.drawText(corner, r - inset, t + inset + hint * 0.85f, paint);
            paint.setTextAlign(Paint.Align.CENTER);
            if (key.longPressTexts().size() > 1) {
                canvas.drawCircle(r - keyRadiusPx, b - keyRadiusPx, 3.0f, paint);
            }
        } else if (ReteKeyboardView.canBeHeld(key)) {
            // Nothing in the corner. Ctrl, Meta, Alt and Tab used to carry a ring that filled in
            // when they latched; the face itself now says it — armed keys take the soft accent and
            // held ones are drawn inverted — and a second mark saying the same thing was one mark
            // too many. The branch stays so these keys do not fall through to the hold dot below:
            // that they can be held is what the fill is already telling you.
        } else if (key.hasLongPressControl()) {
            paint.setColor(palette.hintOn(fill));
            canvas.drawCircle(r - keyRadiusPx, t + keyRadiusPx, 3.0f, paint);
        }
    }

    /**
     * The space key's mark: the open box that has meant "one space" on printed listings and in
     * type samples for as long as there have been either — a box with its top side missing. Drawn
     * rather than typed, because the character for it (U+2423) is missing from the fonts on the
     * older devices this keyboard is built to run on, and a key that draws nothing is worse than
     * one that draws a word.
     */
    private void drawSpaceMark(Canvas canvas, float l, float t, float r, float b) {
        float width = Math.min((r - l) * 0.30f, (b - t) * 0.62f);
        float height = width * 0.52f;
        float cx = (l + r) * 0.5f;
        float cy = (t + b) * 0.5f;
        float left = cx - width * 0.5f;
        float right = cx + width * 0.5f;
        float top = cy - height * 0.5f;
        float bottom = cy + height * 0.5f;
        float stroke = Math.max(2.0f, height * 0.16f);
        Paint.Style style = paint.getStyle();
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(stroke);
        spaceMarkPath.rewind();
        spaceMarkPath.moveTo(left, top);
        spaceMarkPath.lineTo(left, bottom);
        spaceMarkPath.lineTo(right, bottom);
        spaceMarkPath.lineTo(right, top);
        canvas.drawPath(spaceMarkPath, paint);
        paint.setStyle(style);
    }

    private static boolean isSpaceKey(SoftwareKeySpec key) {
        String id = key.stableKeyId();
        return ReteKeyboardView.SPACE_KEY_ID.equals(id) || "touch.rd.space".equals(id);
    }

    /**
     * Sizes {@link #paint} so {@code label} fits a cell of the given size, tracking cell size.
     * {@code narrowed} is how much of its usual width the key has kept: 1 at the usual gap.
     */
    private void fitLabel(String label, int cellWidth, int cellHeight, float narrowed) {
        float cap = cellHeight * KeyLabelFit.HEIGHT_RATIO;
        // The floor is what keeps a word readable on a full-width key. A key narrowed by a
        // widened gap takes the floor down with it, or the floor is what pushes the word off it.
        float minSize = 8.5f * view.getResources().getDisplayMetrics().density * narrowed;
        paint.setTextSize(cap);
        float measured = paint.measureText(label);
        float size = KeyLabelFit.fitSize(
            measured, cap, cellWidth * KeyLabelFit.WIDTH_RATIO, minSize);
        paint.setTextSize(size);
    }

    /**
     * A key's face. A key that is <em>held</em> — locked down until it is pressed again, rather
     * than armed for the next keystroke — is drawn inverted: the face takes the ink colour and the
     * label takes the face's, which is the strongest thing a two-colour key can say and reads at a
     * glance from across the keyboard. Armed-for-one-key keeps the softer accent, so the two
     * states cannot be mistaken for each other.
     */
    private int keyFillColor(SoftwareKeySpec key) {
        if (key.isControl()) {
            ControlKey control = key.control();
            if (control == ControlKey.SHIFT) {
                if (view.modifiers.shiftLocked()) {
                    return palette.keyLatchedFace();
                }
                if (view.modifiers.shiftActive()) {
                    return palette.keyAccent;
                }
            }
            if (control == ControlKey.NUMLOCK && view.numpadMode == NumpadMode.NUMBERS) {
                // Num lock on means digits, as on any keyboard: the pad starts locked, and it is
                // turning it off that reaches the arrows.
                return palette.keyAccent;
            }
            if (control == ControlKey.FUNCTION_LOCK && view.numpadMode == NumpadMode.FUNCTIONS) {
                return palette.keyAccent;
            }
            if (view.remoteDesktopMode
                    && (control == ControlKey.REMOTE_DESKTOP || control == ControlKey.LAYOUT_TOGGLE)) {
                // The globe wears the accent while the mode is on: it is walking the remote list.
                return palette.keyAccent;
            }
            if (view.modifiers.modifierLocked(control)) {
                return palette.keyLatchedFace();
            }
            if (view.modifiers.modifierActive(control)) {
                return palette.keyAccent;
            }
        }
        ControlKey held = ReteKeyboardView.heldModifierOf(key);
        if (held != null) {
            // A number whose hold turns a modifier on is where that modifier is let go again.
            if (view.isHeld(key)) {
                return palette.keyLatchedFace();
            }
            if (view.modifiers.isActive(held)) {
                return palette.keyAccent;
            }
        }
        if (view.tabHeld && ReteKeyboardView.isTabKey(key)) {
            // Tab latched down is held, not armed, so it inverts like the modifiers do.
            return palette.keyLatchedFace();
        }
        if (view.capsLocked && ReteKeyboardView.CAPS_KEY_ID.equals(key.stableKeyId())) {
            // Caps on reads the same way a held Tab does: the strongest thing a face can say.
            return palette.keyLatchedFace();
        }
        if (!key.enabled() && !key.isControl()) {
            return palette.keyDisabled;
        }
        return palette.keyFace;
    }
}
