package com.retekey;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.os.Build;
import android.util.DisplayMetrics;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import com.retekey.core.CheonjiinInterpreter;
import com.retekey.core.ControlKey;
import com.retekey.core.FlickDirection;
import com.retekey.core.Fn;
import com.retekey.core.KeyModifier;
import com.retekey.core.KeyRepeatSettings;
import com.retekey.core.LatchState;
import com.retekey.core.ModifierLatches;
import com.retekey.core.ProjectKeyEvent;
import com.retekey.core.RawKey;
import com.retekey.core.RawKeyPhase;
import com.retekey.core.RemoteDesktopKeys;
import com.retekey.core.SemanticInput;

@SuppressLint("ViewConstructor")
public final class ReteKeyboardView extends View {
    public interface InputSink {
        void accept(ProjectKeyEvent event);
    }

    private static final String PREFS = "retekey_view";
    private static final String KEY_LAST_LETTERS = "last_letter_layout";

    /** The Tab key's stable id, which the hold latch paints and addresses its events to. */
    private static final String TAB_KEY_ID = "touch.edit.tab";
    static final String CAPS_KEY_ID = "touch.key.capslock";

    /** The space bar, which is drawn as a bar rather than labelled with a word. */
    static final String SPACE_KEY_ID = "touch.text.space";

    /** The key that walks the letter layouts; it is captioned with the one it is showing. */
    static final String LAYOUT_TOGGLE_KEY_ID = "touch.layout.toggle";
    private final InputSink sink;
    final KeyFeedback feedback;
    private final LatchState shiftLayer = new LatchState();

    /** Ctrl, Meta and Alt: tap to arm for one key, hold to lock. */
    private final ModifierLatches modifierLatches = new ModifierLatches();

    final ModifierCoordinator modifiers =
        new ModifierCoordinator(shiftLayer, modifierLatches);

    /**
     * Whether Tab is currently latched down. Not an armed modifier: the editor has been sent Tab's
     * down half and has not been sent the up, so as far as it knows a finger is still on the key.
     */
    boolean tabHeld;

    /**
     * Whether Caps Lock is on, as far as this keyboard knows. The editor owns the real state; this is
     * what the face shows, flipped on every tap of the key so the two stay in step from here.
     */
    boolean capsLocked;

    /**
     * One finger, and the key it is holding. Typing with two thumbs means two of these at once, so
     * each carries its own long-press and auto-repeat timers rather than sharing the view's.
     */
    final class Touch {
        final int pointerId;
        float downX;
        float downY;
        // The grid this finger's indexes were taken from. Another finger can switch the page
        // mid-press, and row/key would then point into a different keyboard.
        final String grid;
        // Not final: a finger that slides a slop clear of its key takes the key it slid onto.
        int row;
        int key;
        // Which press this was, over the whole life of the view: settling types in press order,
        // and the map is keyed by pointer id, which reuse can hand out in any order.
        final int serial = nextTouchSerial++;
        boolean holdConsumed;
        boolean repeatFired;
        /** The 천지인 direction guide is showing for this finger. */
        boolean guideOpen;
        /** Which way the finger has gone since the guide opened; null means it is still still. */
        CheonjiinInterpreter.Flick guideDirection;
        /** The strip of hold candidates this finger is choosing from, or null. */
        HoldPicker picker;
        /** Which candidate the finger is on while the strip is up. */
        int pickerIndex;
        /** Whether the finger has moved off its key since the strip came up. */
        boolean pickerMoved;
        /** A made-up candidate list for pictures (ScreenshotActivity); null in real use. */
        List<String> pickerPreview;
        /** A modifier this finger armed the moment it came down (§15.37), or null. */
        ControlKey heldModifier;
        /** What that modifier's latch held before this finger landed on it (review R11). */
        LatchState.State latchBeforePress;
        /** What {@link #typedCount} was then, so the lift can see whether a key used it. */
        int typedAtDown;
        final Runnable onHold = () -> handleLongPress(this);
        final Runnable onRepeat = () -> handleRepeat(this);

        Touch(int pointerId, int row, int key, String grid, float downX, float downY) {
            this.pointerId = pointerId;
            this.downX = downX;
            this.downY = downY;
            this.row = row;
            this.key = key;
            this.grid = grid;
        }
    }

    final android.util.SparseArray<Touch> touches = new android.util.SparseArray<>();
    private int nextTouchSerial;

    /** How many keystrokes have been sent; a held Shift reads it to see whether it was used. */
    private int typedCount;

    /** What the syllable being spelled expects next; the service keeps it up to date. */
    private JamoExpectation.Kind expectedJamo = JamoExpectation.Kind.NONE;

    // Held-key auto-repeat (space, enter, backspace, arrows, letters …), configured in settings.
    private boolean repeatEnabled = KeyRepeatSettings.DEFAULT_ENABLED;
    private int repeatDelayMs = KeyRepeatSettings.DEFAULT_DELAY_MS;
    private int repeatIntervalMs = KeyRepeatSettings.DEFAULT_INTERVAL_MS;

    // Held strongly so the weak listener registration in the preferences survives; it applies
    // settings changes (feedback strengths, height) to a keyboard that is already on screen.
    private final SharedPreferences.OnSharedPreferenceChangeListener prefsListener =
        (changed, key) -> reloadPreferences();

    enum Page { LETTERS, SPECIAL_CHARS, SPECIAL_KEYS, MENU }

    /**
     * Whether the letters page is the remote-desktop page: the chosen physical layout's caps, every
     * key a key event (RemoteDesktopLayouts). Kept across sessions — it is a mode for an app one
     * goes back to, and the menu tile or the page's own RD key turns it off.
     */
    boolean remoteDesktopMode;
    KeyboardLayoutId remoteDesktopLayout = RemoteDesktopLayouts.DEFAULT;

    /** The remote layouts chosen for the orientation last read, and what they were parsed from. */
    private java.util.List<KeyboardLayoutId> remoteDesktopList;
    private String remoteDesktopListSource;

    /** A screenshot of one remote layout, not the user's list. */
    boolean remoteDesktopPreview;

    /** What the 12-key pages' own cells show: Hangul, digits, or the cursor cluster. */
    PhoneOverlay phoneOverlay = PhoneOverlay.NONE;

    /** Whether a code point is being typed, in which case the keys are the hex pad. */
    boolean unicodeEntry;

    /** What the pad's top strip reads: the digits so far and the character they name. */
    String unicodePreview = "U+";

    /** A layout handed in whole for pictures (ScreenshotActivity's numbers-row proof); null in real use. */
    KeyboardLayout previewLayout;

    /** Whether what is being echoed was chosen from a hold rather than typed by a plain press. */
    boolean flashFromChoice;

    /** Whether the echo box is drawn at all, and how much of the keyboard shows through it. */
    boolean echoBoxEnabled = EchoBoxSettings.DEFAULT_ENABLED;

    /** Nothing drawn for a moment and taken away: no flash, press shade or echo (issue #15). */
    boolean still;
    int echoBoxOpacity = EchoBoxSettings.DEFAULT_OPACITY;

    /**
     * How far a finger must go for a drag to be a drag. Kept small so the letter arrives at once —
     * that is the whole reason to drag rather than tap twice — but above the touch slop so an
     * ordinary press cannot become one by accident. It was 14 dp; taps whose fingertip slid 14–20
     * dp — ordinary when typing fast — came out as flicked letters on 천지인 (emulator,
     * 2026-09-16). A meant flick travels well past 18 dp on a key two columns wide.
     */
    private static final float FLICK_DP = 18.0f;

    /** How far past a key's edge a finger drifts before the press becomes the neighbour's (dp). */
    private static final float RETARGET_DP = 16.0f;

    /** The shortest hold that types a key's alternate rather than its letter. */
    private static final int ALTERNATE_HOLD_MS = 520;

    /** Whether a digit row (1–0) sits above the letter rows in this orientation. */
    boolean numberRowEnabled = NumberRowSettings.DEFAULT_ENABLED;

    /** How far a finger may wander before it is judged to have left its key. */
    private final int touchSlopPx;
    private final int flickDistancePx;

    /**
     * How far past a key's edge a finger has to travel before the press becomes the neighbour's.
     *
     * <p>The system's touch slop is the distance at which a press stops being a tap, which is not
     * the same question: a fast tap rolls a few millimetres as the finger lands and lifts, and at
     * the slop distance that roll was handing the press to the key below — ⌫ typed a space, space
     * sent Enter (owner's report, 2026-09-16). Sliding to a neighbour on purpose is a deliberate
     * movement and still works; it just has to mean it.
     */
    private final int retargetPx;
    KeyboardLayoutId letterLayoutId = KeyboardLayoutId.KO_DUBEOLSIK;

    /** Whether the editor now focused takes numbers, in which case the keypad is what is shown. */
    private boolean numericField;
    Page page = Page.LETTERS;
    NumpadMode numpadMode = NumpadMode.NUMBERS;

    /** Invoked when the 설정 tile is tapped; the host service opens the settings screen. */
    private Runnable onOpenSettings;

    /** Invoked with an editor context-menu id (copy/paste/undo) for the host to perform. */
    private Fn.IntConsumer onEditCommand;

    /** Invoked when the 날짜 tile is tapped; the host inserts the current date and time. */
    private Runnable onInsertDate;

    /** Invoked when the 키보드전환 tile is tapped; the host opens the input-method picker. */
    private Runnable onSwitchIme;

    /** Invoked when the 키보드관리 tile is tapped; the host opens the enable-keyboards screen. */
    private Runnable onManageIme;

    /** Invoked when the 한자 key is tapped; the host converts the reading to Hanja. */
    private Runnable onHanja;
    private Runnable onUnicodeInput;
    private Runnable onNotepad;
    private Runnable onClipboard;
    private Fn.Consumer<BarSlot> onHoldSlot;
    private Runnable onIpaFind;
    private Runnable onIpaChart;
    private Runnable onFloatingToggle;
    private Runnable onThemeCycle;
    private Runnable onKanaModifier;
    private Fn.Consumer<KeyboardLayoutId> onLayoutChanged;

    /** User-adjustable multiplier on the base keyboard height, persisted across sessions. */
    private static final long FLASH_MS = 180;
    boolean flashing;
    String flashLabel;

    private final Runnable onFlashElapsed = () -> {
        flashing = false;
        flashLabel = null;
        invalidate();
    };

    /**
     * The height multiplier for the orientation being drawn. NaN until it is first needed: the
     * default depends on the screen and on how many rows the layout has, neither of which the
     * constructor can ask for safely.
     */
    /** The height in percent of the screen; 0 until the first read resolves it. */
    private int heightPercent;
    private Object accessibilityProvider;
    final KeyboardRenderer renderer = new KeyboardRenderer(this);
    private final PhoneTyping phoneTyping = new PhoneTyping(this);

    public ReteKeyboardView(Context context, InputSink sink) {
        super(context);
        this.sink = Objects.requireNonNull(sink, "sink");
        float density = context.getResources().getDisplayMetrics().density;
        numberRowEnabled = readNumberRow();
        KeyboardLayouts.setNumberRowHolds(AppPrefs.numberRowHolds(prefs()));
        this.touchSlopPx = ViewConfiguration.get(context).getScaledTouchSlop();
        this.flickDistancePx = Math.max(touchSlopPx, Math.round(FLICK_DP * density));
        this.retargetPx = Math.max(touchSlopPx, Math.round(RETARGET_DP * density));
        setFocusable(true);
        setFocusableInTouchMode(true);
        setClickable(true);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN) {
            accessibilityProvider = KeyboardAccessibilityProvider.install(this,
                new KeyboardAccessibilityProvider.HostCallbacks() {
                    @Override
                    public KeyboardLayout currentLayout() {
                        return layout();
                    }

                    @Override
                    public ModifierCoordinator modifiers() {
                        return modifiers;
                    }

                    @Override
                    public void activateTap(int rowIndex, int keyIndex) {
                        activateCellForAccessibility(rowIndex, keyIndex);
                    }

                    @Override
                    public boolean activateLongPress(int rowIndex, int keyIndex) {
                        return activateLongPressForAccessibility(rowIndex, keyIndex);
                    }
                });
        }
        feedback = new KeyFeedback(context);
        feedback.reload(prefs());
        letterLayoutId = restoreLetterLayout();
    }

    /** Sets the handler the 설정 tile runs to open settings; the service owns the launch. */
    public void setOnOpenSettings(Runnable handler) {
        this.onOpenSettings = handler;
    }

    /** Sets the handler for editor context-menu commands (copy/paste/undo) from menu tiles. */
    public void setOnEditCommand(Fn.IntConsumer handler) {
        this.onEditCommand = handler;
    }

    /** Sets the handler the 날짜 tile runs to insert the current date and time. */
    public void setOnInsertDate(Runnable handler) {
        this.onInsertDate = handler;
    }

    /** Sets the handler the 키보드전환 tile runs to open the input-method picker. */
    public void setOnSwitchIme(Runnable handler) {
        this.onSwitchIme = handler;
    }

    /** Sets the handler the 키보드관리 tile runs to open the enable-keyboards settings screen. */
    public void setOnManageIme(Runnable handler) {
        this.onManageIme = handler;
    }

    /** Sets the handler the 한자 key runs to convert the reading before the cursor to Hanja. */
    public void setOnHanja(Runnable handler) {
        this.onHanja = handler;
    }

    public void setOnKanaModifier(Runnable handler) {
        this.onKanaModifier = handler;
    }

    public void setOnThemeCycle(Runnable handler) {
        this.onThemeCycle = handler;
    }

    public void setOnFloatingToggle(Runnable handler) {
        this.onFloatingToggle = handler;
    }

    /** Told which letter layout the globe key moved to, so the host can name it on screen. */
    public void setOnLayoutChanged(Fn.Consumer<KeyboardLayoutId> handler) {
        this.onLayoutChanged = handler;
    }

    /** The letter layout in use — what the letter keys type, whichever page is showing. */
    public KeyboardLayoutId letterLayoutId() {
        return letterLayoutId;
    }

    private java.util.List<KeyboardLayoutId> cachedLetterOrder;
    private String cachedLetterOrderSource;

    /** The layouts the globe key walks, as the user ordered them in settings. */
    java.util.List<KeyboardLayoutId> letterOrder() {
        ScreenOrientation orient = orientation();
        String stored = OrientedPrefs.getString(prefs(), LetterLayouts.KEY_ORDER, orient, null);
        String source = orient + "|" + stored;
        if (cachedLetterOrder == null || !source.equals(cachedLetterOrderSource)) {
            cachedLetterOrder = LetterLayouts.parse(stored);
            cachedLetterOrderSource = source;
        }
        return cachedLetterOrder;
    }

    /**
     * Opens on the keypad for a field that takes numbers, and returns to the user's own layout for
     * the next field that does not. Nothing is stored: this is what the editor asked for, not a
     * choice the user made, and it must not survive the field it was made for.
     */
    public void setNumericField(boolean numeric) {
        if (numeric == numericField) {
            // Nothing to do, and nothing to disturb: moving between two ordinary fields must not
            // put the user back on the letters page they had left on purpose.
            return;
        }
        cancelAllTouches();
        numericField = numeric;
        letterLayoutId = numeric ? KeyboardLayoutId.PAD_KEYPAD : restoreLetterLayout();
        page = Page.LETTERS;
        phoneOverlay = PhoneOverlay.NONE;
        modifiers.clearShift();
        requestLayout();
        invalidate();
    }

    /**
     * What the composer is in the middle of, so a touch on the line between a consonant key and a
     * vowel key can be settled by what can actually follow (TouchTargets).
     */
    public void setExpectedJamo(JamoExpectation.Kind expected) {
        expectedJamo = expected == null ? JamoExpectation.Kind.NONE : expected;
    }

    /** Re-reads the layout order and lands on a layout that is still enabled. */
    public void reloadLetterLayouts() {
        cachedLetterOrder = null;
        cachedLetterOrderSource = null;
        java.util.List<KeyboardLayoutId> order = letterOrder();
        letterLayoutId = LetterLayouts.landing(order, letterLayoutId, numericField);
        // The page is being rebuilt under whatever fingers are on it: the key one of them is
        // holding may not be there afterwards. Their timers go, and a modifier one of them armed
        // is taken back rather than left for the next page (review R11/W6).
        cancelAllTouches();
        requestLayout();
        invalidate();
    }

    /** The layout the globe key was last left on, when it is still one the user enabled. */
    private KeyboardLayoutId restoreLetterLayout() {
        java.util.List<KeyboardLayoutId> order = letterOrder();
        String stored = prefs().getString(KEY_LAST_LETTERS, null);
        if (stored != null) {
            for (KeyboardLayoutId id : order) {
                if (id.name().equals(stored)) {
                    return id;
                }
            }
        }
        return LetterLayouts.firstOf(order);
    }

    SharedPreferences prefs() {
        return getContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    /** The height of the screen as it is being held now — what the percentage is a percentage of. */
    private int screenHeightPx() {
        DisplayMetrics metrics = getResources().getDisplayMetrics();
        return KeyboardHeightPrefs.screenHeightPx(orientation(), metrics);
    }

    /** The height in use, resolving it from preferences the first time anything asks. */
    private int heightPercent() {
        if (heightPercent <= 0) {
            DisplayMetrics metrics = getResources().getDisplayMetrics();
            heightPercent = KeyboardHeightPrefs.percent(
                prefs(),
                orientation(),
                screenHeightPx(),
                Math.max(metrics.widthPixels, metrics.heightPixels),
                metrics.density);
        }
        return heightPercent;
    }

    /** The current height, as a percentage of the screen. */
    public int keyboardHeightPercent() {
        return heightPercent();
    }

    /** Sets the height in percent of the screen, clamps it, optionally persists it, re-lays out. */
    public void setKeyboardHeightPercent(int percent, boolean persist) {
        int clamped = KeyboardHeightPercent.clamp(percent);
        if (clamped == heightPercent() && !persist) {
            return;
        }
        heightPercent = clamped;
        if (persist) {
            KeyboardHeightPrefs.setPercent(prefs(), orientation(), clamped);
        }
        requestLayout();
        invalidate();
    }

    /** The height the keyboard asks for on its own: the height setting's share of the screen. */
    int desiredHeightPx() {
        return KeyboardHeightPercent.heightPx(heightPercent(), screenHeightPx());
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int width = MeasureSpec.getSize(widthMeasureSpec);
        int desired = desiredHeightPx();
        int height;
        switch (MeasureSpec.getMode(heightMeasureSpec)) {
            case MeasureSpec.EXACTLY:
                height = MeasureSpec.getSize(heightMeasureSpec);
                break;
            case MeasureSpec.AT_MOST:
                height = Math.min(desired, MeasureSpec.getSize(heightMeasureSpec));
                break;
            default:
                height = desired;
                break;
        }
        setMeasuredDimension(width, height);
    }

    /** The layout currently drawn and hit-tested, including layer, shift, and keypad mode. */
    public KeyboardLayout layout() {
        if (previewLayout != null) {
            return previewLayout;
        }
        if (unicodeEntry) {
            // While a code point is being typed the keys are the digits it is made of; anything
            // else would be a key that cannot be pressed for the thing on screen.
            return PageLayouts.unicodeEntry();
        }
        switch (page) {
            case SPECIAL_CHARS:
                // Remote desktop has a frame of its own and no numbers row on any of its pages.
                return KeyboardLayouts.of(KeyboardLayoutId.SPECIAL_CHARS, false,
                    numberRowEnabled && !remoteDesktopMode);
            case SPECIAL_KEYS:
                return PageLayouts.specialKeys(numpadMode);
            case MENU:
                return PageLayouts.menu();
            default:
                if (remoteDesktopMode) {
                    return KeyboardLayouts.remoteDesktop(
                        RemoteDesktopLayouts.current(remoteDesktopList(), remoteDesktopLayout),
                        modifiers.shiftActive());
                }
                if (phoneOverlay != PhoneOverlay.NONE
                    && (letterLayoutId == KeyboardLayoutId.KO_CHEONJIIN
                        || letterLayoutId == KeyboardLayoutId.KO_NARATGEUL
                        || letterLayoutId == KeyboardLayoutId.JA_FLICK)) {
                    return PhoneLayouts.phone(
                        letterLayoutId, phoneOverlay, modifiers.shiftActive());
                }
                return KeyboardLayouts.of(
                    letterLayoutId, modifiers.shiftActive(), numberRowEnabled);
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        prefs().registerOnSharedPreferenceChangeListener(prefsListener);
        feedback.prepare();
        reloadPreferences();
    }

    @Override
    protected void onDetachedFromWindow() {
        prefs().unregisterOnSharedPreferenceChangeListener(prefsListener);
        cancelAllTouches();
        removeCallbacks(phoneTyping.endMultiTap);
        removeCallbacks(onFlashElapsed);
        flashing = false;
        flashLabel = null;
        renderer.letGoOfBitmap();
        feedback.release();
        super.onDetachedFromWindow();
    }

    /** Applies persisted settings (feedback strengths and height) to the on-screen keyboard. */
    private void reloadPreferences() {
        cachedLetterOrder = null;
        cachedLetterOrderSource = null;
        // Read here, when a preference changes, not on every frame (RFC-0014 F15).
        feedback.reload(prefs());
        repeatEnabled = prefs().getBoolean(
            KeyRepeatSettings.KEY_ENABLED, KeyRepeatSettings.DEFAULT_ENABLED);
        echoBoxEnabled = prefs().getBoolean(
            EchoBoxSettings.KEY_ENABLED, EchoBoxSettings.DEFAULT_ENABLED);
        echoBoxOpacity = EchoBoxSettings.clampOpacity(prefs().getInt(
            EchoBoxSettings.KEY_OPACITY, EchoBoxSettings.DEFAULT_OPACITY));
        still = ScreenTheme.still(getContext());
        repeatDelayMs = KeyRepeatSettings.clampDelay(prefs().getInt(
            KeyRepeatSettings.KEY_DELAY_MS, KeyRepeatSettings.DEFAULT_DELAY_MS));
        repeatIntervalMs = KeyRepeatSettings.clampInterval(prefs().getInt(
            KeyRepeatSettings.KEY_INTERVAL_MS, KeyRepeatSettings.DEFAULT_INTERVAL_MS));
        renderer.reloadPreferences();
        boolean nextNumberRow = readNumberRow();
        if (nextNumberRow != numberRowEnabled) {
            cancelAllTouches();
        }
        numberRowEnabled = nextNumberRow;
        int row = KeyboardLayouts.numberRowRevision();
        KeyboardLayouts.setNumberRowHolds(AppPrefs.numberRowHolds(prefs()));
        if (row != KeyboardLayouts.numberRowRevision()) {
            cancelAllTouches();
        }
        boolean nextRemoteMode = prefs().getBoolean(RemoteDesktopLayouts.PREF_MODE, false);
        KeyboardLayoutId nextRemoteLayout = remoteDesktopLayout;
        if (!remoteDesktopPreview) {
            nextRemoteLayout = RemoteDesktopLayouts.resolve(
                prefs().getString(RemoteDesktopLayouts.PREF_CURRENT,
                    prefs().getString(RemoteDesktopLayouts.PREF_KEY, null)));
        }
        if (nextRemoteMode != remoteDesktopMode || nextRemoteLayout != remoteDesktopLayout) {
            cancelAllTouches();
        }
        remoteDesktopMode = nextRemoteMode;
        remoteDesktopLayout = nextRemoteLayout;
        // Read the key this orientation actually writes. Reading the un-suffixed one meant every
        // preference change — including the height's own write — put the height back to default,
        // which is why neither the size keys nor the settings slider appeared to do anything.
        DisplayMetrics metrics = getResources().getDisplayMetrics();
        int stored = KeyboardHeightPrefs.percent(
            prefs(),
            orientation(),
            screenHeightPx(),
            Math.max(metrics.widthPixels, metrics.heightPixels),
            metrics.density);
        if (stored != heightPercent()) {
            heightPercent = stored;
            requestLayout();
        }
        invalidate();
    }

    /** A bar tap on a modifier: arm it for one key (or cancel an arming / clear a lock). */
    public void tapModifierFromBar(ControlKey control) {
        if (!ModifierLatches.handles(control)) {
            return;
        }
        modifiers.tap(control);
        invalidate();
    }

    public void setModifierLockFromBar(ControlKey control, boolean down) {
        if (control != ControlKey.SHIFT && !ModifierLatches.handles(control)) {
            return;
        }
        modifiers.setLockFromBar(control, down);
        invalidate();
    }

    /** Clears transient one-shot and pointer state when the editor session changes. */
    public void resetLayerState() {
        modifiers.clearAll();
        releaseTabHoldIfLatched();
        cancelAllTouches();
        feedback.reload(prefs());
        invalidate();
    }

    /**
     * Flashes the whole keyboard for a moment so a keystroke is visible at the panel level, not
     * only on the one key under the finger. Follows the visual-feedback strength setting, so
     * turning that to zero turns the blink off with it.
     */
    private void flashKeyboard(SoftwareKeySpec key, String typed) {
        flashKeyboard(key, typed, false);
    }

    /**
     * The same, for a character that was <em>chosen</em> — held for, flicked to, picked off a
     * strip. It is echoed in the choosing colour rather than the pressing one, so a hold that
     * lands on the wrong alternate is visible as such at a glance (owner's request, 2026-09-18).
     */
    void flashChoice(SoftwareKeySpec key, String typed) {
        flashKeyboard(key, typed, true);
    }

    private void flashKeyboard(SoftwareKeySpec key, String typed, boolean chosen) {
        if (feedback.visualIntensity() <= 0.0f || still) {
            return;
        }
        removeCallbacks(onFlashElapsed);
        flashing = true;
        flashFromChoice = chosen;
        flashLabel = echoLabel(key, typed);
        invalidate();
        postDelayed(onFlashElapsed, FLASH_MS);
    }

    /**
     * What the echo box should show, or {@code null} for keys that type nothing to echo — the
     * layer switches, the modifiers, backspace, enter. Their own label would say nothing useful
     * blown up to the size of a syllable.
     */
    static String echoLabel(SoftwareKeySpec key, String typed) {
        if (typed != null) {
            return typed;
        }
        if (key == null || key.isControl() || !key.enabled()) {
            return null;
        }
        SemanticInput input = key.semanticInput();
        if (input == null) {
            return null;
        }
        switch (input.kind()) {
            case TEXT:
            case JAMO:
                return key.label();
            case RAW_KEY:
                if (input.isPhysical() && key.stableKeyId().startsWith("touch.rd.")
                        && isRemoteDesktopLetterOrPeriod(input.rawKey())) {
                    return key.label();
                }
                return null;
            default:
                return null;
        }
    }

    private static boolean isRemoteDesktopLetterOrPeriod(RawKey key) {
        if (key == null) {
            return false;
        }
        return key == RawKey.PERIOD
            || (key.ordinal() >= RawKey.A.ordinal() && key.ordinal() <= RawKey.Z.ordinal());
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int width = getWidth();
        int height = getHeight();
        if (width <= 0 || height <= 0) {
            return;
        }
        // The unpressed keyboard (raised keys and labels) is cached to a bitmap and only rebuilt
        // when the layout, highlight state, or size changes; a key press just tints one key.
        renderer.draw(canvas, width, height);
    }

    /** Which way the device is held; the height and the layouts on offer depend on it. */
    ScreenOrientation orientation() {
        return OrientedPrefs.current(getContext());
    }

    private boolean readNumberRow() {
        return OrientedPrefs.getBoolean(
            prefs(), NumberRowSettings.PREF_KEY, orientation(), NumberRowSettings.DEFAULT_ENABLED);
    }

    static boolean isTabKey(SoftwareKeySpec key) {
        String id = key.stableKeyId();
        return TAB_KEY_ID.equals(id) || "touch.rd.tab".equals(id);
    }

    /** Whether holding this key keeps it down: Shift, the three modifiers, and Tab. */
    static boolean canBeHeld(SoftwareKeySpec key) {
        if (key.isControl()) {
            return key.control() == ControlKey.SHIFT
                || key.control() == ControlKey.CAPS_LOCK
                || ModifierLatches.handles(key.control());
        }
        return isTabKey(key) || heldModifierOf(key) != null;
    }

    /** The modifier holding this number turns on and off, or null. */
    static ControlKey heldModifierOf(SoftwareKeySpec key) {
        return key.hasHoldAction() ? key.holdAction().modifier() : null;
    }

    /** Whether it is being held right now — locked, not merely armed for the next key. */
    boolean isHeld(SoftwareKeySpec key) {
        if (heldModifierOf(key) != null) {
            return modifiers.isLocked(heldModifierOf(key));
        }
        if (!key.isControl()) {
            return tabHeld;
        }
        if (key.control() == ControlKey.SHIFT) {
            return modifiers.shiftLocked();
        }
        if (key.control() == ControlKey.CAPS_LOCK) {
            return capsLocked;
        }
        return modifiers.modifierLocked(key.control());
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        int index = event.getActionIndex();
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
            case MotionEvent.ACTION_POINTER_DOWN:
                // Every finger gets its own key. Typing fast rolls — the next finger lands before
                // the last one lifts — and a keyboard that only hears the first and last pointer
                // loses everything pressed in between.
                beginTouch(event.getPointerId(index), event.getX(index), event.getY(index));
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_POINTER_UP:
                endTouch(event.getPointerId(index), event.getX(index), event.getY(index));
                return true;
            case MotionEvent.ACTION_MOVE:
                moveTouches(event);
                return true;
            case MotionEvent.ACTION_CANCEL:
                cancelAllTouches();
                return true;
            default:
                return true;
        }
    }

    @Override
    public boolean performClick() {
        super.performClick();
        return true;
    }

    /** Starts this finger on the key under it, with its own hold and repeat timers. */
    private void beginTouch(int pointerId, float x, float y) {
        // A new finger settles every letter still riding on an earlier one. Keys type on release
        // so a fingertip can slide to its neighbour, but in a fast roll the fingers can lift out
        // of press order — and the 12-key automata read 획추가-before-ㄱ as a stroke with nothing
        // to act on, so the stroke is lost and the consonant lands plain. Typing the earlier key
        // now fixes the order at the last moment it is still known. Control keys stay held: a
        // modifier chord is two fingers down at once, and must remain one.
        settlePendingTaps();
        KeyboardLayout layout = layout();
        int[] target = TouchTargets.resolve(
            layout, getWidth(), getHeight(), x, y, expectedJamo);
        if (target == null) {
            return;
        }
        int rowIndex = target[0];
        int keyIndex = target[1];
        SoftwareKeySpec hitKey = layout.rows().get(rowIndex).get(keyIndex);
        if (!hitKey.enabled() && !hitKey.isControl()) {
            // Vacated / disabled cells do not accept presses or fire click feedback.
            return;
        }
        Touch touch = new Touch(pointerId, rowIndex, keyIndex, gridSignature(), x, y);
        touches.put(pointerId, touch);
        armModifierOnPress(touch, hitKey);
        // Give immediate press feedback: a haptic tick, a click sound, and a visual highlight.
        feedback.playKeyDown();
        invalidate();
        armTimers(touch, hitKey);
    }

    /**
     * Shift and the Ctrl/Alt/Meta latches take effect the moment the finger lands, not when it
     * lifts. Typing fast rolls one key into the next, and a Shift whose finger left after the
     * letter's did typed the letter unshifted and then armed itself for the key after it: 빠가다
     * came out as ㅂ까다 (§15.37).
     */
    private void armModifierOnPress(Touch touch, SoftwareKeySpec key) {
        if (!key.isControl()) {
            return;
        }
        ControlKey control = key.control();
        if (control != ControlKey.SHIFT && !ModifierLatches.handles(control)) {
            return;
        }
        touch.latchBeforePress = modifiers.press(control);
        touch.heldModifier = control;
        touch.typedAtDown = typedCount;
        invalidate();
    }

    /**
     * The finger that armed a modifier has lifted. If a key was typed while it was down, that key
     * used the modifier, so the one-shot is spent here rather than left for the next key.
     */
    private void releaseModifier(Touch touch) {
        if (touch.heldModifier == null || typedCount == touch.typedAtDown) {
            return;
        }
        if (modifiers.releaseAfterTyped(touch.heldModifier, holdsTheSameModifier(touch))) {
            invalidate();
        }
    }

    /** A finger's hold and repeat timers, armed for whichever key it is on now. */
    private void armTimers(Touch touch, SoftwareKeySpec key) {
        switch (KeyHoldPolicy.actionFor(key, repeatEnabled)) {
            case HOLD:
                postDelayed(touch.onHold, holdDelayFor(key));
                break;
            case REPEAT:
                postDelayed(touch.onRepeat, repeatDelayMs);
                break;
            default:
                break;
        }
    }

    /**
     * How long a finger must stay for a hold to act. A key that types its alternate waits longer
     * than the system's long press: at the platform's 400 ms, a fifth of the presses in a measured
     * run of ordinary typing came out as the alternate instead of the letter (§15.38). The keys
     * that switch a state — Shift, the modifiers — keep the system's own timing, because there
     * nothing is typed by mistake.
     */
    private int holdDelayFor(SoftwareKeySpec key) {
        int system = ViewConfiguration.getLongPressTimeout();
        return key.hasLongPress() || key.hasHoldAction() ? Math.max(system, ALTERNATE_HOLD_MS) : system;
    }

    /**
     * A finger has moved. It keeps the key it started on until it is a touch slop clear of that
     * key's cell, and then takes the key it moved onto. A press therefore survives the roll of a
     * fingertip — which is most of what "the key didn't register" turns out to be — while a finger
     * that genuinely slides to the next key types that one.
     */
    private void moveTouches(MotionEvent event) {
        KeyboardLayout layout = layout();
        String grid = gridSignature();
        for (int pointer = 0; pointer < event.getPointerCount(); pointer++) {
            Touch touch = touches.get(event.getPointerId(pointer));
            if (touch == null || touch.holdConsumed || touch.repeatFired
                || !touch.grid.equals(grid)) {
                // Nothing to retarget, or a hold has already acted, or the page changed under it.
                continue;
            }
            float x = event.getX(pointer);
            float y = event.getY(pointer);
            if (touch.picker != null) {
                // The strip is up: the finger slides along it; the column under it is the choice.
                if (!touch.pickerMoved && escapedKey(layout, touch, x, y)) {
                    touch.pickerMoved = true;
                }
                int index = touch.picker.indexAt(columnAt(layout, x), touch.pickerMoved);
                if (index != touch.pickerIndex) {
                    touch.pickerIndex = index;
                    invalidate();
                }
                continue;
            }
            if (touch.guideOpen) {
                // The guide is up: the finger is choosing, not typing. It types when it lifts.
                CheonjiinInterpreter.Flick aimed =
                    FlickDirection.of(x - touch.downX, y - touch.downY, flickDistancePx);
                if (aimed != touch.guideDirection) {
                    touch.guideDirection = aimed;
                    invalidate();
                }
                continue;
            }
            if (tryFlick(layout, touch, x, y)) {
                continue;
            }
            if (!driftedOffKey(layout, touch, x, y)) {
                continue;
            }
            int[] target = TouchTargets.resolve(
                layout, getWidth(), getHeight(), x, y, JamoExpectation.Kind.NONE);
            if (target == null || (target[0] == touch.row && target[1] == touch.key)) {
                continue;
            }
            int rowIndex = target[0];
            int keyIndex = target[1];
            SoftwareKeySpec nextKey = layout.rows().get(rowIndex).get(keyIndex);
            removeCallbacks(touch.onHold);
            removeCallbacks(touch.onRepeat);
            if (touch.heldModifier != null) {
                unwindModifier(touch);
                touch.heldModifier = null;
                touch.latchBeforePress = null;
            }
            touch.row = rowIndex;
            touch.key = keyIndex;
            touch.downX = x;
            touch.downY = y;
            armModifierOnPress(touch, nextKey);
            invalidate();
            armTimers(touch, nextKey);
        }
    }

    /**
     * A drag off a 12-key key types that key's dragged letter at once. Such a key never hands its
     * finger to the neighbour, because on those pages leaving the key is itself the input.
     */
    private boolean tryFlick(KeyboardLayout layout, Touch touch, float x, float y) {
        SoftwareKeySpec key = layout.rows().get(touch.row).get(touch.key);
        if (PhoneTyping.isCycleKey(key)) {
            CheonjiinInterpreter.Flick sideways =
                FlickDirection.of(x - touch.downX, y - touch.downY, flickDistancePx);
            if (sideways != CheonjiinInterpreter.Flick.LEFT
                && sideways != CheonjiinInterpreter.Flick.RIGHT) {
                // Up and down mean nothing on these keys, so the press stays a tap.
                return false;
            }
            removeCallbacks(touch.onHold);
            removeCallbacks(touch.onRepeat);
            touch.holdConsumed = true;
            phoneTyping.typeCyclePick(key, sideways == CheonjiinInterpreter.Flick.RIGHT);
            feedback.playKeyDown();
            flashKeyboard(key, null);
            return true;
        }
        if (key.hasFlicks()) {
            CheonjiinInterpreter.Flick way =
                FlickDirection.of(x - touch.downX, y - touch.downY, flickDistancePx);
            if (way == null) {
                return false;
            }
            removeCallbacks(touch.onHold);
            removeCallbacks(touch.onRepeat);
            touch.holdConsumed = true;
            typeSpecFlick(key, way);
            touch.guideOpen = true;
            touch.guideDirection = way;
            invalidate();
            return true;
        }
        KanaFlick.Key kana = KanaFlick.of(key);
        if (kana != null) {
            CheonjiinInterpreter.Flick way =
                FlickDirection.of(x - touch.downX, y - touch.downY, flickDistancePx);
            if (way == null) {
                return false;
            }
            removeCallbacks(touch.onHold);
            removeCallbacks(touch.onRepeat);
            touch.holdConsumed = true;
            phoneTyping.typeKanaFlick(key, kana, way);
            touch.guideOpen = true;
            touch.guideDirection = way;
            invalidate();
            return true;
        }
        if (!key.stableKeyId().startsWith("touch.cheonjiin.")) {
            return false;
        }
        CheonjiinInterpreter.Flick direction =
            FlickDirection.of(x - touch.downX, y - touch.downY, flickDistancePx);
        if (direction == null) {
            return false;
        }
        removeCallbacks(touch.onHold);
        removeCallbacks(touch.onRepeat);
        // The press is spent: the release must not type the key's tap letter as well.
        touch.holdConsumed = true;
        CheonjiinInterpreter.Key phoneKey = CheonjiinInterpreter.Key.valueOf(
            key.stableKeyId().substring("touch.cheonjiin.".length())
                .toUpperCase(java.util.Locale.ROOT));
        typeFlick(key, phoneKey, direction);
        // Show the same guide with the chosen way lit, so a drag says what it did and which way
        // it went — the letter alone leaves the gesture unexplained. An empty cell still consumes
        // the press: a drag that points at nothing types nothing, rather than the key's own letter.
        touch.guideOpen = true;
        touch.guideDirection = direction;
        invalidate();
        return true;
    }

    /** The 천지인 key this spec drives, or null when it is not one of them. */
    /** Types a key's own declared flick; a direction with nothing there types nothing. */
    private void typeSpecFlick(SoftwareKeySpec key, CheonjiinInterpreter.Flick direction) {
        String text = key.flickText(direction);
        if (text == null) {
            feedback.playKeyDown();
            return;
        }
        send(ProjectKeyEvent.softwareDown(key.stableKeyId(), SemanticInput.text(text)));
        resetPhoneInterpreters();
        consumeOneShotShift();
        feedback.playKeyDown();
        flashChoice(key, visibleFlickText(text));
    }

    /** What to show for a flick's text: the ZWNJ — Persian's half-space — is invisible by trade. */
    static String visibleFlickText(String text) {
        return "\u200c".equals(text) ? "⌴" : text;
    }

    static CheonjiinInterpreter.Key phoneKeyOf(SoftwareKeySpec key) {
        String id = key.stableKeyId();
        if (!id.startsWith("touch.cheonjiin.")) {
            return null;
        }
        return CheonjiinInterpreter.Key.valueOf(
            id.substring("touch.cheonjiin.".length()).toUpperCase(java.util.Locale.ROOT));
    }

    /**
     * Types what dragging {@code direction} off this 천지인 key means, and says whether it meant
     * anything. A direction with no letter behind it — above a consonant, or below one whose group
     * has no tense letter — types nothing, which is why the guide leaves that cell empty.
     */
    private boolean typeFlick(SoftwareKeySpec key, CheonjiinInterpreter.Key phoneKey,
            CheonjiinInterpreter.Flick direction) {
        String label = CheonjiinInterpreter.flickLabel(phoneKey, direction);
        if (label == null) {
            return false;
        }
        phoneTyping.emit(key, phoneTyping.cheonjiin.flick(phoneKey, direction));
        phoneTyping.restartMultiTapTimeout();
        feedback.playKeyDown();
        flashChoice(key, label);
        performClick();
        return true;
    }

    /** Types a key's held alternate — the digit on a 천지인 key, whatever it is elsewhere. */
    private void typeLongPress(SoftwareKeySpec key) {
        typeLongPress(key, 0);
    }

    /** Types the key's {@code index}-th alternate — the one a strip was lifted on. */
    private void typeLongPress(SoftwareKeySpec key, int index) {
        if (!key.hasLongPress()) {
            return;
        }
        send(key.longPressEvent(index));
        resetPhoneInterpreters();
        consumeOneShotShift();
        feedback.playKeyDown();
        flashChoice(key, key.longPressTexts().get(index));
        performClick();
    }

    /** The grid column under {@code x}, clamped to the keyboard. */
    private int columnAt(KeyboardLayout layout, float x) {
        int width = getWidth();
        if (width <= 0) {
            return 0;
        }
        int column = (int) Math.floor(x / width * layout.columns());
        return Math.max(0, Math.min(layout.columns() - 1, column));
    }

    /** Whether a finger has left its key's cell by more than a touch slop. */
    /** The same, but with the wider margin a press must cross before it changes keys. */
    private boolean driftedOffKey(KeyboardLayout layout, Touch touch, float x, float y) {
        SoftwareKeySpec key = layout.rows().get(touch.row).get(touch.key);
        int startColumn = layout.startColumn(touch.row, touch.key);
        return TouchTargeting.escaped(x, y,
            layout.columnEdge(startColumn, getWidth()),
            layout.rowEdge(touch.row, getHeight()),
            layout.columnEdge(startColumn + key.columnSpan(), getWidth()),
            layout.rowEdge(touch.row + 1, getHeight()),
            retargetPx);
    }

    private boolean escapedKey(KeyboardLayout layout, Touch touch, float x, float y) {
        SoftwareKeySpec key = layout.rows().get(touch.row).get(touch.key);
        int startColumn = layout.startColumn(touch.row, touch.key);
        return TouchTargeting.escaped(x, y,
            layout.columnEdge(startColumn, getWidth()),
            layout.rowEdge(touch.row, getHeight()),
            layout.columnEdge(startColumn + key.columnSpan(), getWidth()),
            layout.rowEdge(touch.row + 1, getHeight()),
            touchSlopPx);
    }

    /** What the grid of cells depends on: the same keys in the same places means the same value. */
    String gridSignature() {
        return page + "|" + letterLayoutId + "|" + numpadMode + "|" + phoneOverlay
            + "|" + unicodeEntry + "|" + remoteDesktopMode + "|" + UserLayouts.revision()
            + "|" + numberRowEnabled + "|" + KeyboardLayouts.numberRowRevision();
    }

    /** Returns the live key for {@code touch} if the grid and coordinates are still valid. */
    private SoftwareKeySpec keyForTouch(Touch touch) {
        if (!touch.grid.equals(gridSignature())) {
            return null;
        }
        java.util.List<java.util.List<SoftwareKeySpec>> rows = layout().rows();
        if (touch.row < 0 || touch.row >= rows.size()) {
            return null;
        }
        java.util.List<SoftwareKeySpec> row = rows.get(touch.row);
        if (touch.key < 0 || touch.key >= row.size()) {
            return null;
        }
        return row.get(touch.key);
    }

    /** Fires the held key once and schedules the next repeat, until the finger lifts. */
    private void handleRepeat(Touch touch) {
        if (touches.get(touch.pointerId) != touch) {
            return;
        }
        SoftwareKeySpec key = keyForTouch(touch);
        if (key == null) {
            forget(touch);
            invalidate();
            return;
        }
        if (!KeyHoldPolicy.repeatsOnHold(key)) {
            return;
        }
        if (!phoneTyping.emitPhoneKey(key)) {
            send(pressEventWithModifiers(key));
            if (key.semanticInput() != null
                    && key.semanticInput().kind() == SemanticInput.Kind.RAW_KEY) {
                consumeRawKeyModifiers();
            }
        }
        touch.repeatFired = true;
        feedback.playKeyDown();
        flashKeyboard(key, null);
        postDelayed(touch.onRepeat, repeatIntervalMs);
    }

    /** Ends this finger's key: it types unless a hold already acted for it. */
    private void endTouch(int pointerId, float x, float y) {
        Touch touch = touches.get(pointerId);
        if (touch == null) {
            return;
        }
        forget(touch);
        invalidate();
        if (touch.holdConsumed || touch.repeatFired) {
            // A hold already acted — shift lock, a layer switch, an alternate, or auto-repeat — so
            // the release must not also fire the tap.
            return;
        }
        if (!touch.grid.equals(gridSignature())) {
            // Another finger switched the page while this one was down; its key is gone.
            return;
        }
        if (touch.picker != null) {
            // Held, slid, lifted: the candidate the finger is on is what types.
            SoftwareKeySpec held = layout().rows().get(touch.row).get(touch.key);
            if (touch.pickerMoved || escapedKey(layout(), touch, x, y)) {
                touch.pickerIndex = touch.picker.indexAt(columnAt(layout(), x), true);
            }
            typeLongPress(held, Math.min(touch.pickerIndex, held.longPressTexts().size() - 1));
            return;
        }
        if (touch.guideOpen) {
            // Held, then lifted: whatever the guide was showing under the finger is what types.
            SoftwareKeySpec held = layout().rows().get(touch.row).get(touch.key);
            CheonjiinInterpreter.Flick aimed =
                FlickDirection.of(x - touch.downX, y - touch.downY, flickDistancePx);
            if (aimed == null && KeyHoldPolicy.guideRestTypesTap(held)) {
                typeTapped(held);
            } else if (aimed == null) {
                typeLongPress(held);
            } else if (held.hasFlicks()) {
                typeSpecFlick(held, aimed);
            } else if (KanaFlick.of(held) != null) {
                phoneTyping.typeKanaFlick(held, KanaFlick.of(held), aimed);
            } else {
                typeFlick(held, phoneKeyOf(held), aimed);
            }
            return;
        }
        if (tryFlick(layout(), touch, x, y)) {
            // A drag too quick to have reported a move on the way is still a drag.
            return;
        }
        // The finger types the key it is on, which moves are what decide. Where it happens to lift
        // is not a second chance to disagree: a release re-tested against the layout drops the
        // keystroke whenever the fingertip drifted a pixel, and the drift is what people notice.
        SoftwareKeySpec held = layout().rows().get(touch.row).get(touch.key);
        if (held.isControl()) {
            if (touch.heldModifier != null) {
                // Armed when it went down; the lift only decides whether it was used.
                releaseModifier(touch);
            } else {
                applyControl(held.control());
            }
            flashKeyboard(held, null);
            performClick();
            return;
        }
        if (held.enabled()) {
            typeTapped(held);
        }
    }

    /** Types an enabled, non-control key: the armed chord, the 12-key run, or the plain press. */
    private void typeTapped(SoftwareKeySpec held) {
        if (tryArmedModifierChord(held)) {
            flashKeyboard(held, null);
            performClick();
            return;
        }
        if (!phoneTyping.emitPhoneKey(held)) {
            send(pressEventWithModifiers(held));
        }
        if (held.semanticInput() != null
                && held.semanticInput().kind() == SemanticInput.Kind.RAW_KEY) {
            consumeRawKeyModifiers();
        } else {
            consumeOneShotShift();
        }
        flashKeyboard(held, null);
        performClick();
    }

    /**
     * Types every finger still waiting to type on release, in the order it went down, and spends
     * its press so the release types nothing more. Fingers whose press already acted — a hold, a
     * repeat, an open flick guide — and fingers on control keys are left exactly as they are.
     */
    private void settlePendingTaps() {
        java.util.List<Touch> pending = new java.util.ArrayList<>(touches.size());
        for (int i = 0; i < touches.size(); i++) {
            pending.add(touches.valueAt(i));
        }
        java.util.Collections.sort(pending, (a, b) -> Integer.compare(a.serial, b.serial));
        for (Touch touch : pending) {
            if (touch.holdConsumed || touch.repeatFired || touch.guideOpen || touch.picker != null) {
                continue;
            }
            // Asked for each finger: the tap before it may have turned the page (RFC-0018 L3).
            SoftwareKeySpec held = keyForTouch(touch);
            if (held == null || held.isControl() || !held.enabled()) {
                continue;
            }
            removeCallbacks(touch.onHold);
            removeCallbacks(touch.onRepeat);
            touch.holdConsumed = true;
            typeTapped(held);
        }
    }

    /**
     * Every keystroke the keyboard sends, counted. A Shift held while a letter is tapped has to
     * know whether that letter used it: if it did, letting Shift up must not leave it armed for
     * the next key as well (§15.37).
     */
    void send(ProjectKeyEvent event) {
        typedCount++;
        sink.accept(remoteDesktopMode ? asUsKey(event) : event);
    }

    /**
     * In remote-desktop mode the keyboard is a US keyboard wearing other caps (owner, 2026-11-18):
     * a character typed from the !# page or a hold goes out as the US key that types it, Shift
     * included, and that page's Backspace, Enter and Esc as a keyboard's keys, so the far
     * machine's IME reads them by position. What a US keyboard has no key for stays text.
     */
    /** This orientation's remote layouts, re-read only when the stored list changes. */
    java.util.List<KeyboardLayoutId> remoteDesktopList() {
        if (remoteDesktopPreview) {
            // The picture shows the list a first run has: this layout, with QWERTY beside it.
            return RemoteDesktopLayouts.parseList(
                remoteDesktopLayout.name() + "," + KeyboardLayoutId.EN_QWERTY.name(), null);
        }
        String stored = OrientedPrefs.getString(
            prefs(), RemoteDesktopLayouts.PREF_LIST, orientation(), null);
        String source = orientation() + "|" + stored;
        if (remoteDesktopList == null || !source.equals(remoteDesktopListSource)) {
            remoteDesktopList = RemoteDesktopLayouts.parseList(stored,
                prefs().getString(RemoteDesktopLayouts.PREF_KEY, null));
            remoteDesktopListSource = source;
        }
        return remoteDesktopList;
    }

    private static ProjectKeyEvent asUsKey(ProjectKeyEvent event) {
        SemanticInput input = event.semanticInput();
        SemanticInput key = RemoteDesktopKeys.asUsKey(input);
        return key == input ? event : ProjectKeyEvent.softwareDown(event.stableKeyId(), key);
    }

    /** Drops a finger's timers and its claim on a key. */
    private void forget(Touch touch) {
        removeCallbacks(touch.onHold);
        removeCallbacks(touch.onRepeat);
        touches.remove(touch.pointerId);
    }

    /** The gesture was cancelled: no finger types. */
    private void cancelAllTouches() {
        for (int i = touches.size() - 1; i >= 0; i--) {
            Touch touch = touches.valueAt(i);
            removeCallbacks(touch.onHold);
            removeCallbacks(touch.onRepeat);
            unwindModifier(touch);
        }
        touches.clear();
        invalidate();
    }

    /**
     * A finger on a modifier that never lifted — it slid off the keyboard, the view was rebuilt
     * under it, the window went away. The press is taken back: the latch goes to what it held
     * before that finger landed. Where a key was typed while it was down, the chord happened, so
     * the one-shot is spent the way a release spends it instead. Before this, a canceled Shift
     * stayed armed and shifted whatever was typed next (review finding R11).
     */
    private void unwindModifier(Touch touch) {
        if (modifiers.unwind(
                touch.heldModifier,
                touch.latchBeforePress,
                typedCount != touch.typedAtDown,
                holdsTheSameModifier(touch))) {
            invalidate();
        }
    }

    /** Whether another finger still down is holding the same modifier this one armed. */
    private boolean holdsTheSameModifier(Touch canceled) {
        for (int i = touches.size() - 1; i >= 0; i--) {
            Touch other = touches.valueAt(i);
            if (other != canceled && other.heldModifier == canceled.heldModifier) {
                return true;
            }
        }
        return false;
    }

    /**
     * With a soft Ctrl armed, a letter key runs the matching editor command (Ctrl+A/C/V/X/Z/Y)
     * instead of typing the letter, so those shortcuts work from the on-screen keyboard too.
     */
    /**
     * With a soft Ctrl/Alt/Meta armed, a letter key is sent as a real key chord (e.g. Ctrl+B)
     * instead of typed. Rich editors turn Ctrl+A/C/V/X/Z/Y into select-all/copy/paste/cut/undo/redo
     * via {@code onKeyShortcut}; terminals receive the control code (Ctrl+B → 0x02). The armed
     * modifiers are one-shot: consumed after the chord.
     */
    private boolean tryArmedModifierChord(SoftwareKeySpec key) {
        Set<KeyModifier> mods = modifiers.chordModifiersForLetter();
        if (mods.isEmpty()) {
            return false;
        }
        SemanticInput input = key.semanticInput();
        if (input == null) {
            return false;
        }
        RawKey rawKey = input.kind() == SemanticInput.Kind.JAMO
            // A Korean key chords as the letter in its place (ChordLetters): Ctrl+ㅊ is Ctrl+C.
            ? ChordLetters.forKeyId(key.stableKeyId())
            : ChordLetters.forText(input);
        if (rawKey == null) {
            return false;
        }
        send(ProjectKeyEvent.softwareDown(
            key.stableKeyId(), SemanticInput.rawKey(rawKey, mods)));
        consumeRawKeyModifiers();
        invalidate();
        return true;
    }

    /**
     * Presses Tab and leaves it pressed, or lets it up again. A tap on Tab types one and is over;
     * this is the other thing a finger can do to a key, and a keyboard drawn on glass has no way
     * to keep one down, so the hold toggles it. No modifier is folded in: an armed Ctrl stays
     * armed for whatever key comes next rather than being spent on the latch.
     */
    private void toggleTabHold() {
        tabHeld = !tabHeld;
        send(ProjectKeyEvent.softwareDown(
            TAB_KEY_ID,
            SemanticInput.rawKey(
                RawKey.TAB,
                EnumSet.noneOf(KeyModifier.class),
                tabHeld ? RawKeyPhase.HOLD : RawKeyPhase.RELEASE)));
    }

    /**
     * Caps Lock: one tap sends the key and flips the face. The editor's own lock is what changes;
     * we only remember which way we last flipped it, so the key reads on or off at a glance.
     */
    private void toggleCapsLock() {
        capsLocked = !capsLocked;
        send(ProjectKeyEvent.softwareDown(
            CAPS_KEY_ID, SemanticInput.rawKey(RawKey.CAPS_LOCK)));
    }

    /**
     * Lets up what this keyboard holds — a latched Tab — while it is still the view on screen and
     * the editor is still the one it was held in (RFC-0014 F3). A rebuilt keyboard starts with
     * nothing held, so a latch left here would never be let up.
     */
    void releaseHeldKeys() {
        releaseTabHoldIfLatched();
    }

    /** Lets a latched Tab up, so a held key cannot outlive the editor it was held in. */
    private void releaseTabHoldIfLatched() {
        if (tabHeld) {
            toggleTabHold();
        }
    }

    /**
     * The modifiers a raw key is sent with: the armed or locked Ctrl, Meta and Alt, and Shift.
     *
     * <p>Shift is here because a raw key has no shifted character to pick — an arrow, Home, Page
     * Down. On a letter the Shift key chooses a layer and that is the whole of its meaning; on a
     * key that has no layer to choose, the only thing it can mean is the chord every keyboard
     * makes with it, which is why Shift+arrow selects text. Without this the Shift key simply did
     * nothing on those keys, on the pad page and on the action bar alike.
     */
    public Set<KeyModifier> rawKeyModifiers() {
        return modifiers.rawKeyModifiers();
    }

    /** Spends whatever one-shot modifiers a raw key just used, Shift included. */
    public void consumeRawKeyModifiers() {
        if (modifiers.consumeOneShots(true, heldModifierFingers())) {
            invalidate();
        }
    }

    /** Folds the active modifiers into a raw key so it forms a chord; other keys are unchanged. */
    private ProjectKeyEvent pressEventWithModifiers(SoftwareKeySpec key) {
        SemanticInput input = key.semanticInput();
        if (input.kind() != SemanticInput.Kind.RAW_KEY) {
            return key.pressEvent();
        }
        Set<KeyModifier> mods = rawKeyModifiers();
        if (mods.isEmpty()) {
            return key.pressEvent();
        }
        return ProjectKeyEvent.softwareDown(key.stableKeyId(), input.withModifiers(mods));
    }

    private void handleLongPress(Touch touch) {
        if (touches.get(touch.pointerId) != touch) {
            return;
        }
        SoftwareKeySpec key = keyForTouch(touch);
        if (key == null) {
            forget(touch);
            invalidate();
            return;
        }
        if (key.isControl() && (key.control() == ControlKey.SHIFT
                || ModifierLatches.handles(key.control()))) {
            // Holding a modifier toggles its lock starting from the pre-press state so holding an
            // already-locked Shift/Ctrl/Alt/Meta unlocks it cleanly.
            LatchState.State before = touch.heldModifier == key.control()
                ? touch.latchBeforePress : null;
            modifiers.hold(key.control(), before);
            touch.holdConsumed = true;
            touch.heldModifier = null;
            touch.latchBeforePress = null;
            if (ModifierLatches.handles(key.control())) {
                feedback.playKeyDown();
            }
            invalidate();
            return;
        }
        if (key.hasLongPressControl()) {
            applyControl(key.longPressControl());
            touch.holdConsumed = true;
            return;
        }
        if (key.hasHoldAction()) {
            touch.holdConsumed = true;
            runHoldAction(key.holdAction());
            return;
        }
        if (phoneKeyOf(key) != null || KanaFlick.of(key) != null || key.hasFlicks()) {
            // A 12-key cell has four letters around it and a digit under it, so holding one shows
            // what is where and waits. Lift without moving and the digit is what you meant; drag
            // to one of the four and lift, and that is.
            touch.guideOpen = true;
            feedback.playKeyDown();
            invalidate();
            return;
        }
        if (key.hasLongPress() && key.longPressTexts().size() > 1) {
            // Several alternates: raise the strip and wait. Lift without moving and the first is
            // what you meant; slide along the strip and lift, and that one is.
            KeyboardLayout layout = layout();
            touch.picker = HoldPicker.place(layout.columns(), touch.row,
                layout.startColumn(touch.row, touch.key), key.columnSpan(),
                key.longPressTexts().size());
            touch.pickerIndex = 0;
            touch.pickerMoved = false;
            feedback.playKeyDown();
            invalidate();
            return;
        }
        if (key.hasLongPress()) {
            // Holding a key types its one alternate straight away. There is no popup to aim at
            // and nothing to drag to: the finger is already where it needs to be.
            send(key.longPressEvent(0));
            // The alternate is not part of a 12-key run, so it ends one.
            resetPhoneInterpreters();
            consumeOneShotShift();
            feedback.playKeyDown();
            flashChoice(key, key.longPressTexts().get(0));
            touch.holdConsumed = true;
            performClick();
        }
    }

    /** A 12-key run ends when the layout or page changes, or the editor does. */
    public void resetPhoneInterpreters() {
        removeCallbacks(phoneTyping.endMultiTap);
        phoneTyping.cheonjiin.reset();
        phoneTyping.naratgeul.reset();
        phoneTyping.endCycleRun();
    }

    /** The toggle's own key turns its overlay on and off; the other key switches straight over. */
    private void togglePhoneOverlay(PhoneOverlay overlay) {
        phoneOverlay = phoneOverlay == overlay ? PhoneOverlay.NONE : overlay;
        // The Hangul run cannot continue across the pad changing meaning under the fingers.
        resetPhoneInterpreters();
        invalidate();
    }

    private void consumeOneShotShift() {
        if (modifiers.consumeOneShots(false, heldModifierFingers())) {
            invalidate();
        }
    }

    private Set<ControlKey> heldModifierFingers() {
        EnumSet<ControlKey> held = EnumSet.noneOf(ControlKey.class);
        for (int i = 0; i < touches.size(); i++) {
            ControlKey mod = touches.valueAt(i).heldModifier;
            if (mod != null) {
                held.add(mod);
            }
        }
        return held;
    }

    /**
     * Shows the symbols page, for the action bar's Sym slot. The `!#` key does the same thing from
     * the keyboard itself; this is the same door with a different handle.
     */
    public void showSpecialChars() {
        cancelAllTouches();
        resetPhoneInterpreters();
        page = Page.SPECIAL_CHARS;
        modifiers.clearShift();
        invalidate();
    }

    /**
     * Puts the view into one named state so a picture can be taken of it. Used only by the debug
     * build's screenshot screen: the README's images have to come from the drawing code itself
     * rather than from a mock-up, and the emulator this project is developed on never gives an IME
     * window a drawing surface, so photographing the real keyboard means drawing it into an
     * ordinary window instead.
     *
     * <p>The spec is a colon-separated name — {@code letters:KO_DUBEOLSIK}, {@code chars},
     * {@code keys:ARROWS}, {@code menu}, {@code unicode}, {@code phone:KO_CHEONJIIN:DIGITS} — so
     * the debug screen can name every page without this class exposing its private state.
     */
    void showPreview(String spec) {
        KeyboardPreview.show(this, spec);
        requestLayout();
        invalidate();
    }

    /** What the hex pad's strip shows: the code typed so far, and the character it names. */
    public void setUnicodePreview(String text) {
        if (unicodePreview.equals(text)) {
            return;
        }
        unicodePreview = text;
        invalidate();
        requestLayout();
    }

    /** Shows or hides the hex pad the U+ entry types on. */
    public void setUnicodeEntry(boolean active) {
        if (unicodeEntry == active) {
            return;
        }
        unicodeEntry = active;
        unicodePreview = "U+";
        cancelAllTouches();
        requestLayout();
        invalidate();
    }

    /** Opens the notepad panel, which the service owns. */
    public void setOnNotepad(Runnable listener) {
        this.onNotepad = listener;
    }

    /** Called when the clipboard tile on the menu page is pressed. */
    public void setOnClipboard(Runnable listener) {
        this.onClipboard = listener;
    }

    /** Called when a held number stands for text or a key combination (NumberRowHold). */
    void setOnHoldSlot(Fn.Consumer<BarSlot> listener) {
        this.onHoldSlot = listener;
    }

    /** Called by the IPA page's Find key: a symbol by the name the user has for it. */
    public void setOnIpaFind(Runnable listener) {
        this.onIpaFind = listener;
    }

    /** Called by the same key held: the symbols by family instead. */
    public void setOnIpaChart(Runnable listener) {
        this.onIpaChart = listener;
    }

    /** Opens the U+ code-point entry, which the service owns. */
    public void setOnUnicodeInput(Runnable listener) {
        this.onUnicodeInput = listener;
    }

    private void runEditCommand(int contextMenuId) {
        if (onEditCommand != null) {
            onEditCommand.accept(contextMenuId);
        }
    }

    @Override
    public boolean dispatchHoverEvent(MotionEvent event) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN
                && accessibilityProvider != null
                && KeyboardAccessibilityProvider.dispatchHover(accessibilityProvider, event)) {
            return true;
        }
        return super.dispatchHoverEvent(event);
    }

    private void activateCellForAccessibility(int rowIndex, int keyIndex) {
        KeyboardLayout layout = layout();
        List<List<SoftwareKeySpec>> rows = layout.rows();
        if (rowIndex < 0 || rowIndex >= rows.size()) {
            return;
        }
        List<SoftwareKeySpec> row = rows.get(rowIndex);
        if (keyIndex < 0 || keyIndex >= row.size()) {
            return;
        }
        SoftwareKeySpec key = row.get(keyIndex);
        if (key.isControl()) {
            applyControl(key.control());
            flashKeyboard(key, null);
        } else if (key.enabled()) {
            typeTapped(key);
        }
        invalidate();
    }

    private boolean activateLongPressForAccessibility(int rowIndex, int keyIndex) {
        KeyboardLayout layout = layout();
        List<List<SoftwareKeySpec>> rows = layout.rows();
        if (rowIndex < 0 || rowIndex >= rows.size()) {
            return false;
        }
        List<SoftwareKeySpec> row = rows.get(rowIndex);
        if (keyIndex < 0 || keyIndex >= row.size()) {
            return false;
        }
        SoftwareKeySpec key = row.get(keyIndex);
        if (key.hasLongPressControl()) {
            applyControl(key.longPressControl());
            invalidate();
            return true;
        }
        if (key.hasHoldAction()) {
            runHoldAction(key.holdAction());
            return true;
        }
        if (key.hasLongPress()) {
            typeLongPress(key, 0);
            return true;
        }
        return false;
    }

    int[] hitTestCellForTest(KeyboardLayout layout, float x, float y) {
        int height = getHeight();
        int width = getWidth();
        if (layout == null || height <= 0 || width <= 0
                || y < 0.0f || y >= height || x < 0.0f || x >= width) {
            return null;
        }
        int rows = layout.rows().size();
        int rowIndex = Math.min(rows - 1, (int) (y * rows / height));
        int column = Math.min(layout.columns() - 1, (int) (x * layout.columns() / width));
        List<SoftwareKeySpec> keys = layout.rows().get(rowIndex);
        int cursor = 0;
        for (int index = 0; index < keys.size(); index++) {
            cursor += keys.get(index).columnSpan();
            if (column < cursor) {
                return new int[] {rowIndex, index};
            }
        }
        return new int[] {rowIndex, keys.size() - 1};
    }

    /** Opens the menu page: a rebuild from a key on it returns the user there. */
    void showMenuPage() {
        page = Page.MENU;
        requestLayout();
        invalidate();
    }

    void setPageForTest(String pageName) {
        page = Page.valueOf(pageName);
        requestLayout();
        invalidate();
    }

    void setLayoutForTest(KeyboardLayoutId id, PhoneOverlay overlay) {
        letterLayoutId = id;
        phoneOverlay = overlay == null ? PhoneOverlay.NONE : overlay;
        requestLayout();
        invalidate();
    }

    void tapShiftForTest(boolean lock) {
        if (lock) {
            modifiers.hold(ControlKey.SHIFT, null);
        } else {
            modifiers.tap(ControlKey.SHIFT);
        }
        invalidate();
    }

    void applyControlForTest(ControlKey control) {
        applyControl(control);
    }

    void typeTappedForTest(SoftwareKeySpec key) {
        typeTapped(key);
    }

    void typeLongPressForTest(SoftwareKeySpec key, int index) {
        typeLongPress(key, index);
    }

    String viewStateForTest() {
        return "page=" + page + " letterLayoutId=" + letterLayoutId
            + " phoneOverlay=" + phoneOverlay + " numpadMode=" + numpadMode
            + " echoBoxEnabled=" + echoBoxEnabled + " echoBoxOpacity=" + echoBoxOpacity + " ";
    }

    /** What holding a number does where it was set to something other than typing. */
    private void runHoldAction(NumberRowHold hold) {
        feedback.playKeyDown();
        switch (hold.kind()) {
            case CONTROL:
                applyControl(hold.control());
                break;
            case LOCK:
                modifiers.hold(hold.control(), null);
                break;
            case SLOT:
                if (onHoldSlot != null) {
                    onHoldSlot.accept(hold.slot());
                }
                break;
            default:
                break;
        }
        invalidate();
    }

    private void applyControl(ControlKey control) {
        switch (control) {
            case SHIFT:
                modifiers.tap(ControlKey.SHIFT);
                break;
            case LAYOUT_TOGGLE:
                // The globe walks the layouts the user enabled, in their order. From another page
                // it just returns to letters, keeping the layout that was last in use. In
                // remote-desktop mode it walks that mode's own list and stays in the mode.
                if (remoteDesktopMode) {
                    if (page == Page.LETTERS) {
                        java.util.List<KeyboardLayoutId> list = remoteDesktopList();
                        remoteDesktopLayout = RemoteDesktopLayouts.next(
                            list, RemoteDesktopLayouts.current(list, remoteDesktopLayout));
                        prefs().edit().putString(
                            RemoteDesktopLayouts.PREF_CURRENT, remoteDesktopLayout.name()).apply();
                    }
                } else if (page == Page.LETTERS) {
                    letterLayoutId = LetterLayouts.next(letterOrder(), letterLayoutId);
                    phoneOverlay = PhoneOverlay.NONE;
                    resetPhoneInterpreters();
                    prefs().edit().putString(KEY_LAST_LETTERS, letterLayoutId.name()).apply();
                    if (onLayoutChanged != null) {
                        onLayoutChanged.accept(letterLayoutId);
                    }
                }
                page = Page.LETTERS;
                modifiers.clearShift();
                break;
            case SPECIAL_CHARS_LAYER:
                page = Page.SPECIAL_CHARS;
                resetPhoneInterpreters();
                modifiers.clearShift();
                break;
            case SPECIAL_KEYS_LAYER:
                page = Page.SPECIAL_KEYS;
                numpadMode = NumpadMode.NUMBERS;
                resetPhoneInterpreters();
                modifiers.clearShift();
                break;
            case MENU_LAYER:
                page = Page.MENU;
                resetPhoneInterpreters();
                modifiers.clearShift();
                break;
            case PREVIOUS_LAYER:
                page = Page.LETTERS;
                resetPhoneInterpreters();
                modifiers.clearShift();
                break;
            case NOTEPAD:
                if (onNotepad != null) {
                    onNotepad.run();
                }
                break;
            case CLIPBOARD:
                if (onClipboard != null) {
                    onClipboard.run();
                }
                break;
            case IPA_FIND:
                if (onIpaFind != null) {
                    onIpaFind.run();
                }
                break;
            case IPA_CHART:
                if (onIpaChart != null) {
                    onIpaChart.run();
                }
                break;
            case UNICODE_INPUT:
                if (onUnicodeInput != null) {
                    onUnicodeInput.run();
                }
                break;
            case PHONE_DIGITS:
                togglePhoneOverlay(PhoneOverlay.DIGITS);
                break;
            case PHONE_NAV:
                togglePhoneOverlay(PhoneOverlay.NAV);
                break;
            case NUMLOCK:
                numpadMode = numpadMode == NumpadMode.ARROWS
                    ? NumpadMode.NUMBERS
                    : NumpadMode.ARROWS;
                break;
            case FUNCTION_LOCK:
                numpadMode = numpadMode == NumpadMode.FUNCTIONS
                    ? NumpadMode.NUMBERS
                    : NumpadMode.FUNCTIONS;
                break;
            case OPEN_SETTINGS:
                if (onOpenSettings != null) {
                    onOpenSettings.run();
                }
                break;
            case HEIGHT_UP:
                setKeyboardHeightPercent(
                    heightPercent() + KeyboardHeightPercent.STEP_PERCENT, true);
                break;
            case HEIGHT_DOWN:
                setKeyboardHeightPercent(
                    heightPercent() - KeyboardHeightPercent.STEP_PERCENT, true);
                break;
            case COPY:
                runEditCommand(android.R.id.copy);
                break;
            case CUT:
                runEditCommand(android.R.id.cut);
                break;
            case PASTE:
                runEditCommand(android.R.id.paste);
                break;
            case UNDO:
                runEditCommand(EditMenuIds.UNDO);
                break;
            case REDO:
                runEditCommand(EditMenuIds.REDO);
                break;
            case SELECT_ALL:
                runEditCommand(android.R.id.selectAll);
                break;
            case INSERT_DATE:
                if (onInsertDate != null) {
                    onInsertDate.run();
                }
                break;
            case SWITCH_IME:
                if (onSwitchIme != null) {
                    onSwitchIme.run();
                }
                break;
            case MANAGE_IME:
                if (onManageIme != null) {
                    onManageIme.run();
                }
                break;
            case HANJA:
                if (onHanja != null) {
                    onHanja.run();
                }
                break;
            case FLOATING_TOGGLE:
                if (onFloatingToggle != null) {
                    onFloatingToggle.run();
                }
                break;
            case KANA_MODIFIER:
                if (onKanaModifier != null) {
                    onKanaModifier.run();
                }
                break;
            case THEME_CYCLE:
                if (onThemeCycle != null) {
                    onThemeCycle.run();
                }
                break;
            case CTRL:
            case META:
            case ALT:
            case RSHIFT:
                // A tap arms it for one key; a hold locks it. Both are view-local: what reaches
                // the editor is the chord the next key makes.
                modifiers.tap(control);
                break;
            case TAB_HOLD:
                toggleTabHold();
                break;
            case CAPS_LOCK:
                toggleCapsLock();
                break;
            case REMOTE_DESKTOP:
                // On or off, the letters are where it shows: from the menu it goes straight there.
                remoteDesktopMode = !remoteDesktopMode;
                prefs().edit().putBoolean(RemoteDesktopLayouts.PREF_MODE, remoteDesktopMode).apply();
                page = Page.LETTERS;
                resetPhoneInterpreters();
                modifiers.clearShift();
                break;
            default:
                break;
        }
        invalidate();
    }
}
