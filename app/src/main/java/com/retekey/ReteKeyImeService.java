package com.retekey;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.inputmethodservice.InputMethodService;
import android.os.Build;
import android.widget.Toast;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.view.inputmethod.InputMethodManager;
import android.view.inputmethod.InputMethodSubtype;
import com.retekey.core.CursorMovePolicy;
import com.retekey.core.DispatchResult;
import com.retekey.core.EditorBounds;
import com.retekey.core.EditorBoundsPredictor;
import com.retekey.core.EditorCapabilities;
import com.retekey.core.EditorEndpoint;
import com.retekey.core.EditorProfile;
import com.retekey.core.ExecutionResult;
import com.retekey.core.HangulInputProcessor;
import com.retekey.core.HardwareSemanticMapper;
import com.retekey.core.IdleSyllableSettle;
import com.retekey.core.InputDispatcher;
import com.retekey.core.InputSessionController;
import com.retekey.core.IpaPanel;
import com.retekey.core.KeyAction;
import com.retekey.core.LatinComposer;
import com.retekey.core.MaterializedCompositionPolicy;
import com.retekey.core.MaterializedCursorMoves;
import com.retekey.core.NumericFieldPolicy;
import com.retekey.core.ProjectKeyEvent;
import com.retekey.core.RomajiKanaComposer;
import com.retekey.core.Scalars;
import com.retekey.core.SemanticInput;
import com.retekey.core.SoftKeyboardVisibilityPolicy;
import com.retekey.core.SynchronizationState;
import com.retekey.core.TelexComposer;
import com.retekey.core.TerminalCompositionSettings;
import com.retekey.core.TextReplacement;
import com.retekey.core.TransitionPlan;

public class ReteKeyImeService extends InputMethodService {
    final HangulInputProcessor inputProcessor =
        new HangulInputProcessor(this::currentEditorProfile, this::characterBeforeCursor);
    final InputDispatcher dispatcher = new InputDispatcher(inputProcessor);

    final InputSessionController<ScaffoldSessionState> sessionController =
        new InputSessionController<>();
    EditorProfile editorProfile = EditorProfile.unsupported();
    private boolean sessionActive;
    private Toast editorFailureToast;
    ReteKeyboardView keyboardView;

    private SoftKeyboardVisibilityPolicy.Mode softKeyboardMode =
        SoftKeyboardVisibilityPolicy.Mode.HIDE_WHEN_HARDWARE;

    /** The package the field being typed into belongs to, for the paths that go by name. */
    String editorPackage;

    /** Physical keys whose down was handled by a service UI/shortcut, so their up is too. */
    private final java.util.Set<Integer> consumedServiceKeys = new java.util.HashSet<>();

    /** Whether a clip on the clipboard may be kept when nobody asked (review R18). */
    final ClipRetentionGuard clipGuard = new ClipRetentionGuard();

    /** Settings by name while the user has not unlocked yet: in memory only (review R04). */
    private final java.util.Map<String, LockedPreferences> lockedPreferences =
        new java.util.HashMap<>();
    private boolean userUnlocked;
    private boolean unlockHandled = true;
    private android.content.BroadcastReceiver unlockReceiver;
    private Toast functionToast;

    /**
     * Where our own writes should have left the cursor in an editor that materialises composition,
     * so a report that matches none of them can be read as the user moving it (issue #7).
     */
    private final MaterializedCursorMoves materializedCursor = new MaterializedCursorMoves();

    final android.os.Handler mainHandler =
        new android.os.Handler(android.os.Looper.getMainLooper());
    boolean floatingMode;

    /** The one way the input view is replaced, never from inside itself (RFC-0014 F1). */
    private final ViewSwap viewSwap = new ViewSwap();

    /** Preference keys the service is writing itself, which need no rebuild (RFC-0014 F11). */
    private final OwnPrefWrites ownWrites = new OwnPrefWrites();

    /** The editor's Latin composers; one is handed to the processor while its layout is up. */
    private final TelexComposer telex = new TelexComposer();
    private final RomajiKanaComposer romaji = new RomajiKanaComposer();

    /** The orientation the current input view was built for; a rotation rebuilds it. */
    ScreenOrientation builtFor;
    private FloatingKeyboardBounds floatingBounds;
    private FloatingKeyboardBounds unicodeBounds;
    private FloatingKeyboardBounds hanjaBounds;

    /**
     * The panel that is open and where it is. Only {@link #showPanel} and
     * {@link #closePanelsQuietly} write it (RFC-0015); the notepad, the clipboard list, the search
     * and the code point in their own fields are what the open panel holds.
     */
    ActivePanel panel = ActivePanel.NONE;

    /** Modifier keys held on a physical keyboard, for action-bar keys pressed meanwhile. */
    final HeldHardwareModifiers heldHardware = new HeldHardwareModifiers();

    /** Hears when a keyboard is unplugged, so what it held is not believed afterwards. */
    private InputDeviceWatcher deviceWatcher;

    /** Whether the focused editor requested a numeric keypad, preserved across view rebuilds. */
    private boolean numericField;
    FloatingKeyboardFrame floatingFrame;

    /**
     * Rebuilds the input view when the action bar is turned on or off, or its slots change.
     *
     * <p>The framework builds the input view once and keeps it: without this, ticking "Show the
     * action bar" in settings did nothing visible until the keyboard happened to be rebuilt for
     * some other reason — a rotation, a restart — which is exactly what it looked like on a Note 20.
     */
    private final SharedPreferences.OnSharedPreferenceChangeListener barPrefsListener =
        (changed, key) -> onViewPrefChanged(key);

    // What the service is made of. Each holds its own state and calls back here for the shared
    // things: the editor session, the panel that is open, and the input view.
    final ClipboardController clipboard = new ClipboardController(this);
    final NotepadController notes = new NotepadController(this);
    final HanjaController hanja = new HanjaController(this);
    final PhoneticController phonetic = new PhoneticController(this);
    final CodePointController codePoint = new CodePointController(this);
    final ActionBarController bar = new ActionBarController(this);
    final EditCommands edits = new EditCommands(this);
    final HardwareKeyboard hardware = new HardwareKeyboard(this);
    final ComposingStrip strip = new ComposingStrip(this);

    private void onViewPrefChanged(String key) {
        if (AppPrefs.requiresInputViewRebuild(key) && !ownWrites.isOwn(key)) {
            rebuildInputView();
        } else if (AppPrefs.requiresOpacityRefresh(key)) {
            if (floatingFrame != null) {
                ScreenOrientation orientation =
                    builtFor != null ? builtFor : OrientedPrefs.current(this);
                floatingFrame.setOpacityPercent(
                    FloatingKeyboardSettings.opacityPercent(viewPrefs(), orientation));
            }
        } else if (AppPrefs.requiresBandRefresh(key)) {
            if (bandFrame != null) {
                bandFrame.refreshBand();
            }
        }
    }

    /** Whether the input view now on screen was built with the action bar. */
    private boolean builtWithBar;

    /** Which side of the keys the action bar was placed on in the current input view. */
    private ActionBarPosition builtBarPosition = ActionBarPosition.ABOVE;
    boolean pendingBuiltWithBar;
    ActionBarPosition pendingBuiltBarPosition = ActionBarPosition.ABOVE;
    private int builtUiMode;
    private boolean pendingViewRebuild;

    /** The frame that reserves the system's bottom band, so it can be asked to measure again. */
    private SystemBandFrame bandFrame;

    @Override
    public View onCreateInputView() {
        // The framework rebuilds the view itself too (a rotation of a visible keyboard): what the
        // old view holds is let up first here, as swapInputView does for our own rebuilds.
        releaseHeldKeys();
        View root = createBandFrame();
        commitBuiltSnapshot();
        return root;
    }

    private View createBandFrame() {
        // Everything the IME shows goes inside the band frame, which keeps the system's own bottom
        // buttons — hide keyboard, switch keyboard — off the keys. Issue #1: without it the bottom
        // row is drawn underneath them and cannot be pressed at all.
        bandFrame = new SystemBandFrame(this, buildInputView());
        return bandFrame;
    }

    private void commitBuiltSnapshot() {
        builtWithBar = pendingBuiltWithBar;
        builtBarPosition = pendingBuiltBarPosition;
        builtUiMode = getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        pendingViewRebuild = false;
    }

    private View buildInputView() {
        ScreenOrientation previous = builtFor;
        builtFor = OrientedPrefs.current(this);
        if (previous != null && previous != builtFor) {
            // Each orientation keeps its own panel places. Reset here, where every rebuild passes:
            // a visible keyboard is rebuilt by the framework itself on a rotation, before
            // onConfigurationChanged can see that the orientation moved (RFC-0014 F10).
            floatingBounds = null;
            unicodeBounds = null;
            hanjaBounds = null;
        }
        pendingBuiltWithBar = false;
        pendingBuiltBarPosition = ActionBarPosition.ABOVE;
        // Whatever candidate view the last build made belongs to a tree that is going away. A
        // branch below that shows candidates makes its own; left pointing at the old one, the
        // phonetic search updated a view no longer on screen and took every letter into a query
        // nobody could see (issue #13).
        hanja.hanjaView = null;
        // The code-point pad floats whatever the keyboard is doing: it is not a page of the
        // keyboard but a small panel of its own, and it replaces the keyboard while it is open.
        floatingMode = panel.floats()
            || FloatingKeyboardSettings.isEnabled(viewPrefs(), builtFor);
        keyboardView = new ReteKeyboardView(this, this::dispatchSoftwareInput);
        keyboardView.setOnOpenSettings(this::openSettings);
        keyboardView.setOnEditCommand(edits::performEditCommand);
        keyboardView.setOnInsertDate(edits::insertCurrentDate);
        keyboardView.setOnSwitchIme(this::showImePicker);
        keyboardView.setOnManageIme(this::openKeyboardManagement);
        keyboardView.setOnHanja(hanja::handleHanja);
        keyboardView.setOnUnicodeInput(codePoint::startUnicodeEntry);
        keyboardView.setOnNotepad(notes::toggleNotepad);
        keyboardView.setOnClipboard(clipboard::toggleClipboardPanel);
        keyboardView.setOnHoldSlot(bar::pressSlot);
        keyboardView.setOnIpaFind(phonetic::startIpaFind);
        keyboardView.setOnIpaChart(phonetic::startIpaChart);
        keyboardView.setOnFloatingToggle(this::toggleFloatingMode);
        keyboardView.setOnThemeCycle(this::cycleTheme);
        keyboardView.setOnKanaModifier(this::applyKanaModifier);
        keyboardView.setOnLayoutChanged(this::announceLayout);
        keyboardView.setNumericField(numericField);
        if (panel == ActivePanel.UNICODE_DOCKED) {
            // The pad docked in place of the keys (issue #14): a rebuild must not drop it.
            keyboardView.setUnicodeEntry(true);
        }
        hardware.reloadHardwareBindings();
        HanjaDictionary.preload(this);
        if (panel == ActivePanel.IPA) {
            // Above the keyboard rather than over the document: a search is typed, so the keys
            // have to stay in reach. (The Hanja candidates float instead — nothing is typed into
            // them, and there the panel is all there is to see.)
            floatingFrame = null;
            hanja.buildCandidatesView(phonetic::endIpaPanel);
            return new PanelFrame(this, hanja.hanjaView, bar.withActionBar(keyboardView),
                keyboardView, PanelFrame.Fit.CONTENT);
        }
        if (panel == ActivePanel.HANJA_DOCKED) {
            // Following a docked keyboard: the list sits above it the way the phonetic search's
            // does, and the keyboard stays where it was, opaque, under the fingers (issue #14).
            floatingFrame = null;
            hanja.buildCandidatesView(hanja::hideHanjaCandidates);
            return new PanelFrame(this, hanja.hanjaView, bar.withActionBar(keyboardView),
                keyboardView, PanelFrame.Fit.CONTENT);
        }
        if (panel == ActivePanel.CLIPBOARD) {
            // Nothing is typed into the clipboard, so it scrolls where the keys are and the app
            // behind keeps its size (issue #8).
            floatingFrame = null;
            return new PanelFrame(
                this, clipboard.buildClipboardPanel(), bar.withActionBar(keyboardView), keyboardView,
                tallPanels() ? PanelFrame.Fit.TALL : PanelFrame.Fit.OVER_KEYS);
        }
        if (panel == ActivePanel.NOTEPAD) {
            // The notepad needs the keys: they keep their height and the notes are above them.
            floatingFrame = null;
            return new PanelFrame(this, notes.buildNotepad(), bar.withActionBar(keyboardView),
                keyboardView, tallPanels() ? PanelFrame.Fit.TALL : PanelFrame.Fit.STRIP);
        }
        if (!floatingMode) {
            floatingFrame = null;
            return bar.withActionBar(keyboardView);
        }
        if (panel == ActivePanel.HANJA_FLOATING) {
            hanja.buildCandidatesView(hanja::hideHanjaCandidates);
            floatingFrame = new FloatingKeyboardFrame(this, hanja.hanjaView);
            floatingFrame.setOpacityPercent(
                FloatingKeyboardSettings.opacityPercent(viewPrefs(), OrientedPrefs.current(this)));
            floatingFrame.setOnClose(hanja::hideHanjaCandidates);
            if (panelPlacement() == PanelPlacement.KEYBOARD_FLOATING) {
                // In the floating keyboard's own place: one position for everything that floats.
                placeLikeTheKeyboard();
                return floatingFrame;
            }
            if (hanjaBounds == null) {
                hanjaBounds = FloatingKeyboardSettings.load(
                    viewPrefs(), FloatingKeyboardSettings.HANJA_PREFIX, builtFor);
            }
            floatingFrame.setOnBoundsChanged(this::onHanjaBoundsChanged);
            if (hanjaBounds != null) {
                floatingFrame.setBounds(hanjaBounds);
            }
            return floatingFrame;
        }
        // The bar rides on the floating panel too: it is part of the keyboard, not part of being
        // docked, and a floating keyboard is where reaching for the menu page costs most.
        floatingFrame = new FloatingKeyboardFrame(this, bar.withActionBar(keyboardView));
        // One opacity for floating panels, whichever panel it is: how see-through something
        // hovering over your document should be is a single preference, not one per panel.
        floatingFrame.setOpacityPercent(
            FloatingKeyboardSettings.opacityPercent(viewPrefs(), OrientedPrefs.current(this)));
        if (panel == ActivePanel.UNICODE_FLOATING) {
            keyboardView.setUnicodeEntry(true);
            // The pad's ✕ is the way out of the entry, not a way to turn the floating keyboard off.
            floatingFrame.setOnClose(codePoint::endUnicodeEntry);
            if (panelPlacement() == PanelPlacement.KEYBOARD_FLOATING) {
                placeLikeTheKeyboard();
                return floatingFrame;
            }
            if (unicodeBounds == null) {
                unicodeBounds = FloatingKeyboardSettings.load(
                    viewPrefs(), FloatingKeyboardSettings.UNICODE_PREFIX, builtFor);
            }
            floatingFrame.setOnBoundsChanged(this::onUnicodeBoundsChanged);
            if (unicodeBounds != null) {
                floatingFrame.setBounds(unicodeBounds);
            }
            return floatingFrame;
        }
        if (floatingBounds == null) {
            floatingBounds = FloatingKeyboardSettings.load(viewPrefs(), builtFor);
        }
        floatingFrame.setOnClose(this::leaveFloatingMode);
        floatingFrame.setOnBoundsChanged(this::onFloatingBoundsChanged);
        if (floatingBounds != null) {
            floatingFrame.setBounds(floatingBounds);
        }
        return floatingFrame;
    }

    /** Whether the notepad and the clipboard take most of the screen here, as they used to. */
    private boolean tallPanels() {
        return FloatingKeyboardSettings.tallPanels(viewPrefs(), builtFor);
    }

    /** Where the Hanja list and the code-point pad go in this orientation (issue #14). */
    PanelPlacement panelPlacement() {
        ScreenOrientation now = OrientedPrefs.current(this);
        return PanelPlacement.of(FloatingKeyboardSettings.panelsFollow(viewPrefs(), now),
            FloatingKeyboardSettings.isEnabled(viewPrefs(), now));
    }

    /** Gives the floating frame the floating keyboard's place, and moves the keyboard with it. */
    private void placeLikeTheKeyboard() {
        if (floatingBounds == null) {
            ScreenOrientation orientation = builtFor != null ? builtFor : OrientedPrefs.current(this);
            floatingBounds = FloatingKeyboardSettings.load(viewPrefs(), orientation);
        }
        floatingFrame.setOnBoundsChanged(this::onFloatingBoundsChanged);
        if (floatingBounds != null) {
            floatingFrame.setBounds(floatingBounds);
        }
    }

    @Override
    public void onConfigurationChanged(android.content.res.Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        ScreenOrientation now = OrientedPrefs.current(this);
        int uiMode = newConfig.uiMode & Configuration.UI_MODE_NIGHT_MASK;
        if (keyboardView == null || (now == builtFor && uiMode == builtUiMode)) {
            return;
        }
        // Turning the device sideways or switching system dark/light theme changes the view.
        replaceInputViewIfCreated();
        updateInputViewShown();
    }

    /**
     * Names the layout the globe key just moved to, so a five-way cycle is not a guessing game —
     * unless the user turned that off or asked for No motion (issue #16).
     */
    private void announceLayout(KeyboardLayoutId id) {
        if (ScreenTheme.namesLayout(this)) {
            showFunctionToast(LetterLayouts.screenName(id));
        }
    }

    SharedPreferences viewPrefs() {
        return AppPrefs.view(this);
    }

    /**
     * Whether the keyboard may read the text of the field being typed in. Not in a password field
     * of any kind (review R03): composing there still works — it uses only what the keyboard
     * itself holds — but select-word, kana and Hanja conversion, the 나랏글 stroke on a written
     * character and the cursor check that reads the preedit back all stay out.
     */
    boolean mayReadEditorText() {
        return editorProfile != null && !editorProfile.capabilities().isSensitive();
    }

    /** A field whose text must not be kept by the keyboard: a password, or "no learning". */
    private static boolean isPrivateField(EditorProfile profile, EditorInfo attribute) {
        return ClipRetentionGuard.isPrivateField(
            profile != null && profile.capabilities().isSensitive(),
            attribute == null ? 0 : attribute.imeOptions);
    }

    /**
     * Every setting, layout and history this keyboard has lives in credential-encrypted storage,
     * which cannot be opened before the user first unlocks the device — and the service is
     * direct-boot aware so that there is a keyboard at the lock screen. Until then every caller,
     * the views and stores included (they all reach storage through this context), gets settings
     * held in memory: defaults, nothing read, nothing written to disk, nothing personal moved to
     * device-protected storage to make the locked keyboard look like the unlocked one (review
     * R04). On unlock the real settings are opened and the keyboard rebuilt from them.
     */
    @Override
    public SharedPreferences getSharedPreferences(String name, int mode) {
        if (isUserUnlocked()) {
            return super.getSharedPreferences(name, mode);
        }
        LockedPreferences locked = lockedPreferences.get(name);
        if (locked == null) {
            locked = new LockedPreferences();
            lockedPreferences.put(name, locked);
        }
        return locked;
    }

    boolean isUserUnlocked() {
        if (userUnlocked || Build.VERSION.SDK_INT < Build.VERSION_CODES.N) {
            return true;
        }
        userUnlocked = UserUnlockWatcher.isUserUnlocked(this);
        if (userUnlocked && !unlockHandled) {
            // Unlocked, and the broadcast has not said so (yet, or ever): reopen the settings
            // from here too. Posted, never inline — this is reached from inside view
            // construction, and rebuilding the view there would re-enter setInputView.
            mainHandler.post(this::onUserUnlocked);
        }
        return userUnlocked;
    }

    /**
     * A keyboard unplugged mid-chord never sends the up for what it held, so what it held is
     * forgotten when it goes (review R17). The listener arrived in API 16; below that a held key
     * is let go of at the next field boundary, which is the other half of the same rule.
     */
    private void watchForKeyboardsGoingAway() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.JELLY_BEAN) {
            return;
        }
        deviceWatcher = InputDeviceWatcher.start(this, mainHandler, deviceId -> {
            heldHardware.forgetDevice(deviceId);
            dispatcher.forgetDevice(deviceId);
        });
    }

    private void stopWatchingForKeyboardsGoingAway() {
        if (deviceWatcher != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN) {
            deviceWatcher.stop(this);
        }
        deviceWatcher = null;
    }

    /** Waits for the first unlock when the service started before it. */
    private void watchForUnlock() {
        if (isUserUnlocked()) {
            return;
        }
        unlockHandled = false;
        android.util.Log.i("ReteKey", "started before unlock: settings held in memory");
        unlockReceiver = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N
            ? UserUnlockWatcher.register(this, this::onUserUnlocked) : null;
    }

    /** Reopens the real settings once, after the first unlock (receiver or first read). */
    private void onUserUnlocked() {
        if (unlockHandled) {
            return;
        }
        unlockHandled = true;
        userUnlocked = true;
        android.util.Log.i("ReteKey", "user unlocked: settings reopened");
        lockedPreferences.clear();
        stopWatchingForUnlock();
        UserLayouts.load(this);
        try {
            viewPrefs().registerOnSharedPreferenceChangeListener(barPrefsListener);
        } catch (RuntimeException unavailable) {
            // The settings then take effect at the next start of a field instead.
        }
        clipboard.clipsLoaded = false;
        // What was written before the unlock joins the real notes, and the list is opened anew.
        notes.closeNotepad();
        floatingBounds = null;
        unicodeBounds = null;
        hanjaBounds = null;
        if (keyboardView != null) {
            keyboardView.reloadLetterLayouts();
        }
        hardware.reloadHardwareBindings();
        rebuildInputView();
    }

    private void stopWatchingForUnlock() {
        if (unlockReceiver == null) {
            return;
        }
        try {
            unregisterReceiver(unlockReceiver);
        } catch (RuntimeException neverRegistered) {
            // Nothing to unhook.
        }
        unlockReceiver = null;
    }

    /**
     * The menu page's Theme key: system → light → dark → system. The keyboard repaints itself off
     * the preference change; the toast is how the user knows which of the three they landed on,
     * since two of them can look identical on a device that is already set that way.
     */
    private void cycleTheme() {
        ThemeMode[] modes = ThemeMode.values();
        ThemeMode next = modes[(ScreenTheme.mode(this).ordinal() + 1) % modes.length];
        ownWrites.write(ThemeMode.PREF_KEY, () -> ScreenTheme.setMode(this, next));
        showFunctionToast(getString(themeLabel(next)));
        // One rebuild, ours: the bar, the band and the floating frame take their palette when they
        // are made, so they need it. The listener's rebuild left the user on the letters page after
        // every press; this one puts them back on the menu page the key is on (RFC-0014 F11).
        replaceInputViewIfCreated();
        if (keyboardView != null) {
            keyboardView.showMenuPage();
        }
        updateInputViewShown();
    }

    private static int themeLabel(ThemeMode mode) {
        switch (mode) {
            case LIGHT:
                return R.string.settings_theme_light;
            case DARK:
                return R.string.settings_theme_dark;
            default:
                return R.string.settings_theme_system;
        }
    }

    /** Flips the floating half-screen keyboard on or off and rebuilds the input view in place. */
    private void toggleFloatingMode() {
        setFloatingMode(!floatingMode);
    }

    /** The floating panel's ✕ key: back to the ordinary docked keyboard. */
    private void leaveFloatingMode() {
        setFloatingMode(false);
    }

    private void setFloatingMode(boolean enabled) {
        ownWrites.write(FloatingKeyboardSettings.KEY_ENABLED, () -> FloatingKeyboardSettings.setEnabled(
            viewPrefs(), OrientedPrefs.current(this), enabled));
        // Rebuilding is the whole switch: onCreateInputView re-reads the mode and returns either
        // the bare keyboard or the floating frame around it.
        replaceInputViewIfCreated();
        updateInputViewShown();
    }

    private void onFloatingBoundsChanged(FloatingKeyboardBounds bounds) {
        floatingBounds = bounds;
        FloatingKeyboardSettings.store(
            viewPrefs(), builtFor != null ? builtFor : OrientedPrefs.current(this), bounds);
    }

    /** The candidate list is its own shape too, and is put where reading it is comfortable. */
    private void onHanjaBoundsChanged(FloatingKeyboardBounds bounds) {
        hanjaBounds = bounds;
        FloatingKeyboardSettings.store(viewPrefs(), FloatingKeyboardSettings.HANJA_PREFIX,
            builtFor != null ? builtFor : OrientedPrefs.current(this), bounds);
    }

    /** The code-point pad is a different size and belongs elsewhere, so it remembers its own place. */
    private void onUnicodeBoundsChanged(FloatingKeyboardBounds bounds) {
        unicodeBounds = bounds;
        FloatingKeyboardSettings.store(
            viewPrefs(), FloatingKeyboardSettings.UNICODE_PREFIX,
            builtFor != null ? builtFor : OrientedPrefs.current(this), bounds);
    }

    /** Opens ReteKey's settings screen from the menu's 설정 tile, hiding the keyboard behind it. */
    private void openSettings() {
        Intent intent = new Intent(this, SettingsActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        launchFromKeyboard(intent);
    }

    /** Opens the system input-method picker (keyboard chooser) from the 키보드전환 tile. */
    private void showImePicker() {
        InputMethodManager manager = Compat.systemService(
            this, Context.INPUT_METHOD_SERVICE, InputMethodManager.class);
        if (manager != null) {
            try {
                manager.showInputMethodPicker();
            } catch (RuntimeException ignored) {
                // Opening the picker must never crash the keyboard.
            }
        }
    }

    /** Starts an activity from the keyboard, hiding it, without ever crashing on a bad intent. */
    private void launchFromKeyboard(Intent intent) {
        try {
            startActivity(intent);
        } catch (RuntimeException ignored) {
            // ActivityNotFound / security failures must not take down the IME.
        }
        requestHideSelf(0);
    }

    /** Opens the system screen for enabling/disabling installed keyboards, from the 키보드관리 tile. */
    private void openKeyboardManagement() {
        Intent intent = new Intent(android.provider.Settings.ACTION_INPUT_METHOD_SETTINGS);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        launchFromKeyboard(intent);
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (hardware.settingsIsCapturingAShortcut()) {
            return super.onKeyDown(keyCode, event);
        }
        if (!event.isCanceled() && !hardware.isAltGrKey(keyCode)) {
            heldHardware.onKey(event.getDeviceId(), keyCode, true);
            heldHardware.reconcile(event.getDeviceId(), keyCode, event.getMetaState());
        }
        if (!hardware.isPersianShiftSpaceOverride(keyCode, event)) {
            if (event.getRepeatCount() == 0 && hardware.handleHardwareFunctionKey(keyCode, event)) {
                consumedServiceKeys.add(keyCode);
                return true;
            }
            if (hardware.isBoundFunctionKey(keyCode, event)) {
                // A held/repeating bound key: swallow the extra downs so the app sees nothing.
                consumedServiceKeys.add(keyCode);
                return true;
            }
        }
        if (hardware.isAltGrKey(keyCode) || hardware.isEmptyAltGr(keyCode, event)) {
            // AltGr is not Alt: the app must not open a menu for it.
            consumedServiceKeys.add(keyCode);
            return true;
        }
        if (codePoint.unicodeEntry != null && codePoint.handleUnicodeKey(keyCode, event)) {
            consumedServiceKeys.add(keyCode);
            return true;
        }
        if (phonetic.ipaPanel != null) {
            IpaKeyRoute route = phonetic.routeForIpaPanel(keyCode, event);
            if (route.consumes()) {
                // Its key-up is ours too; the app never saw the down (onKeyUp).
                phonetic.keysOwnedByIpaPanel.add(keyCode);
                return true;
            }
            if (route.kind() == IpaKeyRoute.Kind.PASS && KeyEvent.isModifierKey(keyCode)) {
                // Shift for a capital: the search stays open and the key goes on as usual.
                return super.onKeyDown(keyCode, event);
            }
        }
        if ((panel.isHanja() || panel == ActivePanel.IPA) && hanja.handleHanjaSelectionKey(keyCode)) {
            consumedServiceKeys.add(keyCode);
            return true;
        }
        if (phonetic.ipaPanel != null) {
            phonetic.endIpaPanel();
        }
        hanja.hideHanjaCandidates();
        if (keyboardView != null) {
            // A physical key ends any 12-key run on screen, the same way an on-screen key that is
            // not part of the run does; otherwise the next tap would continue a run the user left.
            keyboardView.resetPhoneInterpreters();
        }
        if (notes.isWriting() && notes.handleNotepadHardwareKey(keyCode, event)) {
            consumedServiceKeys.add(keyCode);
            return true;
        }
        if (HardwareKeyboard.passThroughChord(event) && !hardware.isAltGrTyping(keyCode, event)) {
            hardware.endSyllableBeforeDelegating(event);
            return super.onKeyDown(keyCode, event);
        }
        if (!hardware.hardwareThroughComposer()) {
            hardware.endSyllableBeforeDelegating(event);
            return super.onKeyDown(keyCode, event);
        }
        return hardware.composeHardwareKey(keyCode, event, true) || super.onKeyDown(keyCode, event);
    }

    @Override
    public boolean onKeyUp(int keyCode, KeyEvent event) {
        if (hardware.settingsIsCapturingAShortcut()) {
            return super.onKeyUp(keyCode, event);
        }
        heldHardware.onKey(event.getDeviceId(), keyCode, false);
        heldHardware.reconcile(event.getDeviceId(), keyCode, event.getMetaState());
        if (phonetic.keysOwnedByIpaPanel.remove(keyCode) || consumedServiceKeys.remove(keyCode)) {
            return true;
        }
        if (!hardware.isPersianShiftSpaceOverride(keyCode, event)
                && hardware.isBoundFunctionKey(keyCode, event)) {
            return true;
        }
        if (HardwareKeyboard.passThroughChord(event) && !hardware.isAltGrTyping(keyCode, event)) {
            return super.onKeyUp(keyCode, event);
        }
        if (!hardware.hardwareThroughComposer()) {
            return super.onKeyUp(keyCode, event);
        }
        return hardware.composeHardwareKey(keyCode, event, false) || super.onKeyUp(keyCode, event);
    }

    @Override
    public boolean onKeyMultiple(int keyCode, int count, KeyEvent event) {
        if (hardware.settingsIsCapturingAShortcut()) {
            return super.onKeyMultiple(keyCode, count, event);
        }
        if (!hardware.isPersianShiftSpaceOverride(keyCode, event)
                && hardware.isBoundFunctionKey(keyCode, event)) {
            return true;
        }
        if (notes.isWriting()) {
            if (event != null && event.getCharacters() != null) {
                notes.flushNotepadComposition();
                notes.notepad.type(Scalars.sanitizeWellFormed(event.getCharacters()));
            }
            return true;
        }
        if (HardwareKeyboard.passThroughChord(event) && !hardware.isAltGrTyping(keyCode, event)) {
            return super.onKeyMultiple(keyCode, count, event);
        }
        if (!hardware.hardwareThroughComposer()) {
            return super.onKeyMultiple(keyCode, count, event);
        }
        return hardware.composeHardwareKey(keyCode, event, false)
            || super.onKeyMultiple(keyCode, count, event);
    }

    @Override
    public void onStartInput(EditorInfo attribute, boolean restarting) {
        editorPackage = attribute == null ? null : attribute.packageName;
        super.onStartInput(attribute, restarting);
        numericField = attribute != null && NumericFieldPolicy.wantsKeypad(attribute.inputType);
        if (keyboardView != null) {
            // A field that takes a phone number or an amount opens on the keypad, the way other
            // keyboards answer one; the layout key walks the user's own list from there.
            keyboardView.setNumericField(numericField);
        }
        mainHandler.removeCallbacks(settleIdleSyllable);
        dispatcher.reset();
        phonetic.keysOwnedByIpaPanel.clear();
        consumedServiceKeys.clear();
        inputProcessor.reset();
        materializedCursor.reset();
        editorProfile = AndroidEditorProfileClassifier.classify(
            attribute,
            Build.VERSION.SDK_INT
        );
        if (TerminalCompositionSettings.appliesTo(editorProfile, composeTerminalOnStrip())) {
            editorProfile = editorProfile.composingOffScreen();
        }
        clipGuard.onField(isPrivateField(editorProfile, attribute),
            android.os.SystemClock.uptimeMillis());
        strip.showComposingStrip("");
        sessionController.start(
            ScaffoldSessionState.EMPTY,
            initialBounds(attribute),
            editorProfile.capabilities()
        );
        sessionActive = true;
        if (keyboardView != null) {
            keyboardView.resetLayerState();
            keyboardView.resetPhoneInterpreters();
        }
        tellTheKeysWhatComesNext();
        hardware.reloadHardwareBindings();
        // Settings may also have changed which physical layout this screen layout uses; the
        // mapper reads that preference, so re-picking it here is what makes the change take.
        hardware.applyHardwareMode();
        if (keyboardView != null) {
            // Settings may have turned the current layout off while the keyboard was away.
            keyboardView.reloadLetterLayouts();
        }
        if (floatingFrame != null) {
            floatingFrame.setOpacityPercent(FloatingKeyboardSettings.opacityPercent(
                viewPrefs(), OrientedPrefs.current(this)));
        }
        if (phonetic.ipaPanel != null) {
            // A search typed for one field must not swallow the next field's text (review R20).
            phonetic.endIpaPanel();
        }
        if (codePoint.unicodeEntry != null) {
            codePoint.endUnicodeEntry();
        }
        hanja.hideHanjaCandidates();
        hardware.updateHardwareMapper(currentSubtype());
    }

    @Override
    public void onCurrentInputMethodSubtypeChanged(InputMethodSubtype newSubtype) {
        super.onCurrentInputMethodSubtypeChanged(newSubtype);
        // A language switch must not carry a half-formed jamo into the new subtype; finalize and
        // reset the composer so no stale syllable surfaces on a later, unrelated keystroke.
        finishComposingInEditor();
        inputProcessor.reset();
        dispatcher.reset();
        hardware.updateHardwareMapper(newSubtype);
    }

    @Override
    public void onFinishInput() {
        // Finalize any half-formed preedit into the editor before tearing down, so leaving a field
        // mid-syllable doesn't drop the underlined composing text. The teardown after it runs
        // whatever the editor does with that last call (manual §15.5, review R10). A held Tab or
        // chord is let up here, on the editor it was held in, not on the next one (RFC-0014 F3).
        try {
            try {
                releaseHeldKeys();
            } catch (RuntimeException editorFailed) {
                logTeardownFailure("release held keys", editorFailed);
            }
            finishComposingInEditor();
        } finally {
            if (sessionActive) {
                sessionController.stopAccepting();
            }
            dispatcher.reset();
            try {
                // The framework's own part is one more finishComposingText on the same editor.
                super.onFinishInput();
            } catch (RuntimeException editorFailed) {
                // Already asked above; an editor that throws at it must not take the service down.
                logTeardownFailure("onFinishInput", editorFailed);
            } finally {
                finishSession();
            }
        }
    }

    /**
     * Commits any active composing region as normal text; a no-op when nothing is composing.
     * Never throws: it is the first step of every teardown, and an editor failing it must not
     * stop the rest (review R10) — the text is then the editor's, as it would be anyway.
     */
    void finishComposingInEditor() {
        try {
            commitSyllableHeldOnTheStrip();
        } catch (RuntimeException editorFailed) {
            logTeardownFailure("strip flush", editorFailed);
            strip.showComposingStrip("");
        }
        InputConnection inputConnection = getCurrentInputConnection();
        if (inputConnection != null) {
            try {
                inputConnection.finishComposingText();
            } catch (RuntimeException editorFailed) {
                // Nothing more can be asked of this editor; the teardown goes on.
                logTeardownFailure("finishComposingText", editorFailed);
            }
        }
    }

    /**
     * A catch this wide could hide a bug of our own (HANDOFF, Hazards), so it leaves a trace —
     * the step and the exception's class only, never a message that might carry typed text.
     */
    /**
     * After an exception mid-interaction: the editor's composition is finished where it stands
     * before the composer starts clean. Resetting only the composer left the editor composing,
     * and the next jamo replaced the syllable on screen (RFC-0014 F12).
     */
    void recoverAfterCrash(String step, RuntimeException crash) {
        logTeardownFailure(step, crash);
        finishComposingInEditor();
        inputProcessor.reset();
    }

    private static void logTeardownFailure(String step, RuntimeException failure) {
        android.util.Log.w("ReteKey", "teardown step failed: " + step + ": "
            + failure.getClass().getName());
    }

    /**
     * Sends the syllable the strip is holding, for an editor that never sees the preedit. There
     * the editor's own composing region holds nothing, so leaving the field, switching language
     * or turning Korean off would simply drop the syllable: it has to be written first.
     */
    private void commitSyllableHeldOnTheStrip() {
        if (editorProfile == null
                || !editorProfile.capabilities().composesOffScreen()
                || !inputProcessor.isComposing()) {
            return;
        }
        DispatchResult flushed = dispatcher.dispatch(
            ProjectKeyEvent.softwareDown("strip.flush", SemanticInput.flush()));
        if (!flushed.actions().isEmpty()) {
            execute(flushed);
        }
        strip.showComposingStrip("");
    }

    /** Where a terminal's half-built syllable is shown — the keyboard's strip, or the terminal. */
    private boolean composeTerminalOnStrip() {
        try {
            return viewPrefs().getBoolean(
                TerminalCompositionSettings.KEY_ON_STRIP,
                TerminalCompositionSettings.DEFAULT_ON_STRIP);
        } catch (RuntimeException unavailable) {
            return TerminalCompositionSettings.DEFAULT_ON_STRIP;
        }
    }

    @Override
    public View onCreateCandidatesView() {
        strip.composingStrip = new ComposingStripView(this);
        return strip.composingStrip;
    }

    /**
     * A hidden strip takes no room. The default keeps its space, which left an empty band above
     * the keys in every app — the candidates view exists for the whole window, not just terminals.
     */
    @Override
    public int getCandidatesHiddenVisibility() {
        return View.GONE;
    }

    /**
     * Hands the keys what the syllable expects next, so a touch on the line between a consonant
     * and a vowel can be read the way the spelling has to go (JamoExpectation).
     */
    private void tellTheKeysWhatComesNext() {
        if (keyboardView != null) {
            keyboardView.setExpectedJamo(JamoExpectation.of(inputProcessor.composingText()));
        }
    }

    @Override
    public void onUnbindInput() {
        if (inputProcessor.isComposing()) {
            finishComposingInEditor();
        }
        inputProcessor.reset();
        dispatcher.reset();
        hardware.hardwareMapper = HardwareSemanticMapper.none();
        finishSession();
        super.onUnbindInput();
    }

    @Override
    public void onDestroy() {
        if (inputProcessor.isComposing()) {
            finishComposingInEditor();
        }
        inputProcessor.reset();
        dispatcher.reset();
        closePanelsQuietly();
        mainHandler.removeCallbacksAndMessages(null);
        if (functionToast != null) {
            functionToast.cancel();
            functionToast = null;
        }
        finishSession();
        stopWatchingForUnlock();
        stopWatchingForKeyboardsGoingAway();
        try {
            android.content.ClipboardManager manager = Compat.systemService(
                this, Context.CLIPBOARD_SERVICE, android.content.ClipboardManager.class);
            if (manager != null) {
                manager.removePrimaryClipChangedListener(clipboard.systemClipChanged);
            }
        } catch (RuntimeException ignored) {
            // Never registered; nothing to unhook.
        }
        try {
            viewPrefs().unregisterOnSharedPreferenceChangeListener(barPrefsListener);
        } catch (RuntimeException ignored) {
            // Never registered, or the preferences are already gone; nothing to unhook.
        }
        super.onDestroy();
    }

    @Override
    public void onCreate() {
        super.onCreate();
        watchForUnlock();
        watchForKeyboardsGoingAway();
        // The layout somebody installed themselves, read once: the pages are drawn from a static
        // that knows nothing of Android (issue #11).
        UserLayouts.load(this);
        // Held for the life of the service: the registration in SharedPreferences is weak, and a
        // listener that is collected is a setting that appears not to work.
        viewPrefs().registerOnSharedPreferenceChangeListener(barPrefsListener);
        try {
            android.content.ClipboardManager manager = Compat.systemService(
                this, Context.CLIPBOARD_SERVICE, android.content.ClipboardManager.class);
            if (manager != null) {
                manager.addPrimaryClipChangedListener(clipboard.systemClipChanged);
            }
        } catch (RuntimeException ignored) {
            // A ROM that will not let the keyboard watch the clipboard still has the list; it
            // then fills from what is copied through the keyboard and what is there when it opens.
        }
    }

    /**
     * Puts a freshly built input view on screen. The framework keeps the one it was given, so any
     * change to what the view is made of — the action bar arriving, the clipboard opening — has to
     * be pushed rather than waited for.
     */
    private void rebuildInputView() {
        if (keyboardView == null) {
            return;
        }
        try {
            swapInputView();
            updateInputViewShown();
        } catch (RuntimeException ignored) {
            // Rebuilding while the window is going away must not take the keyboard with it.
        }
    }

    /**
     * Replaces an already-created input view without crashing when the IME window has never been
     * shown yet (e.g. hardware keyboard connected in hidden mode where {@code mInputFrame} is null).
     * {@code updateInputViewShown()} then lets the framework create the view if needed.
     */
    void replaceInputViewIfCreated() {
        if (keyboardView == null) {
            return;
        }
        try {
            swapInputView();
        } catch (RuntimeException ignored) {
            // Input frame not initialized yet; updateInputViewShown() will trigger creation.
        }
    }

    /**
     * The one place the input view is replaced (RFC-0014 F1, F3). The keys the old view holds — a
     * chord latched on the bar, a latched Tab — are let up first, on this editor, while the old
     * view is still the one on screen; its detach then has nothing left to dispatch. A rebuild
     * asked for meanwhile (letting a key up can close a panel) is served by this one, and one asked
     * for from inside setInputView runs after it rather than inside it.
     */
    private void swapInputView() {
        viewSwap.run(this::releaseHeldKeys, () -> {
            bar.actionBar = null;
            setInputView(createBandFrame());
            commitBuiltSnapshot();
        });
    }

    /** True while held keys are being let up: their releases go straight to the editor. */
    private boolean releasingHeldKeys;

    /** Lets up what the keys on screen hold, so nothing held outlives its view or its editor. */
    private void releaseHeldKeys() {
        releasingHeldKeys = true;
        try {
            if (bar.actionBar != null) {
                bar.actionBar.releaseHeldKeys();
            }
            if (keyboardView != null) {
                keyboardView.releaseHeldKeys();
            }
        } finally {
            releasingHeldKeys = false;
        }
    }

    @Override
    public void onStartInputView(EditorInfo info, boolean restarting) {
        super.onStartInputView(info, restarting);
        clipboard.catchUpWithTheSystemClipboard();
        if (bandFrame != null) {
            // The band was possibly measured while this window was not the one on screen — every
            // rebuild from the settings screen is such a moment — and the insets that mattered then
            // were the settings screen's, not the keyboard's.
            bandFrame.refreshBand();
        }
        // A safety net for the same problem: if the bar was switched on or moved while this view
        // was off screen, or a panel closed quietly on hide, rebuild cleanly when visible again.
        boolean wanted = viewPrefs().getBoolean(
            ActionBarSlots.KEY_ENABLED, ActionBarSlots.DEFAULT_ENABLED);
        ActionBarPosition wantedPosition = bar.actionBarPosition(OrientedPrefs.current(this));
        if (pendingViewRebuild || wanted != builtWithBar
                || (wanted && wantedPosition != builtBarPosition)) {
            rebuildInputView();
        }
    }

    @Override
    public void onFinishInputView(boolean finishingInput) {
        // Finalize any preedit when the keyboard is dismissed so a hidden view never strands
        // underlined composing text; the composer restarts clean when the view returns.
        try {
            finishComposingInEditor();
        } finally {
            inputProcessor.reset();
            closePanelsQuietly();
        }
    }

    @Override
    public void onWindowShown() {
        super.onWindowShown();
        clipboard.catchUpWithTheSystemClipboard();
    }

    @Override
    public void onWindowHidden() {
        super.onWindowHidden();
        closePanelsQuietly();
    }

    /**
     * The notepad and the clipboard list belong to the keyboard being up. Left open behind a
     * dismissed keyboard, they came back in its place the next time any field asked for it — and
     * in an editor that cannot give the keyboard the whole screen, that was a panel trying to open
     * and failing on every keystroke (issue #8). Closing them here saves the note as usual.
     */
    /**
     * Closes open panels cleanly on hide/finish without reallocating the whole input view while the
     * window is disappearing; the next {@link #onStartInputView} rebuilds if the window frame was a
     * dedicated panel.
     */
    private void closePanelsQuietly() {
        if (panel.ownsWindow()) {
            pendingViewRebuild = true;
        }
        dropPanel(ActivePanel.NONE);
        phonetic.keysOwnedByIpaPanel.clear();
        panel = ActivePanel.NONE;
    }

    void showPanel(ActivePanel next) {
        showPanel(next, () -> { });
    }

    /**
     * The one way from a panel to another, or to none (RFC-0015): what the old one held is put
     * away, {@code fill} makes what the new one holds, and the view is rebuilt when either of the
     * two is more than the keyboard itself — including the pad in place of the keys taking over
     * from a panel that owned the window (RFC-0014 F4).
     */
    void showPanel(ActivePanel next, Runnable fill) {
        // Asked to open what is already open, a panel with a frame of its own is built afresh.
        boolean rebuild = panel.needsRebuildTo(next) || (panel == next && next.ownsWindow());
        dropPanel(next);
        // No panel while the next one is made: a store that throws must not leave a panel open
        // with nothing in it, which every later rebuild would fail on.
        panel = ActivePanel.NONE;
        fill.run();
        panel = next;
        if (rebuild) {
            replaceInputViewIfCreated();
        } else if (keyboardView != null) {
            keyboardView.setUnicodeEntry(next.isUnicode());
        }
        updateInputViewShown();
    }

    /** Puts away what the open panel holds, saving a note. Nothing is redrawn here. */
    private void dropPanel(ActivePanel next) {
        notes.putNotepadAway();
        clipboard.clipboardPanel = null;
        phonetic.ipaPanel = null;
        if (panel == ActivePanel.IPA || next != ActivePanel.NONE) {
            phonetic.keysOwnedByIpaPanel.clear();
        }
        // Both candidate panels show themselves in this view; left behind, it was updated unseen
        // (issue #13), and the Hanja list came back empty after a search (RFC-0014 F5).
        hanja.hanjaView = null;
        if (!next.isHanja()) {
            // The caller has just set these for the list about to open.
            hanja.pendingSource = null;
        }
        hanja.pendingReading = null;
        hanja.pendingCandidates = null;
        codePoint.unicodeEntry = null;
        if (keyboardView != null) {
            keyboardView.setUnicodeEntry(false);
        }
    }

    @Override
    public void onUpdateSelection(
        int oldSelStart,
        int oldSelEnd,
        int newSelStart,
        int newSelEnd,
        int candidatesStart,
        int candidatesEnd
    ) {
        super.onUpdateSelection(
            oldSelStart,
            oldSelEnd,
            newSelStart,
            newSelEnd,
            candidatesStart,
            candidatesEnd
        );
        if (!sessionActive) {
            return;
        }
        try {
            if (newSelStart < 0 || newSelEnd < 0) {
                sessionController.updateSelection(
                    sessionController.generation(),
                    EditorBounds.unknown()
                );
                return;
            }
            int composingStart = candidatesStart >= 0
                && candidatesEnd >= candidatesStart ? candidatesStart : -1;
            int composingEnd = composingStart >= 0 ? candidatesEnd : -1;
            EditorBounds reported = EditorBounds.of(
                newSelStart,
                newSelEnd,
                composingStart,
                composingEnd
            );
            if (sessionController.isExecuting()) {
                sessionController.updateSelection(sessionController.generation(), reported);
                return;
            }
            // An editor that materialises composition — a remote-desktop window — has no
            // composing region to judge by, and its dummy buffer's own reports once made the
            // verdict noise that reset the composer mid-syllable (일 became 이ㄹ). Its reports are
            // readable against what our own writes should have left, though (measured against the
            // Microsoft client, 2026-09-13): every echo matches an expectation, and a click on the
            // remote screen matches none.
            boolean remoteDesktop = editorProfile != null
                && editorProfile.capabilities().isRemoteDesktop();
            boolean composesOffScreen = editorProfile != null
                && editorProfile.capabilities().composesOffScreen();
            boolean movedOnTheFarSide = remoteDesktop
                && materializedCursor.isForeignMove(newSelStart, newSelEnd)
                && inputProcessor.isComposing();
            boolean abandon = movedOnTheFarSide
                || (!remoteDesktop && !composesOffScreen && CursorMovePolicy.shouldAbandonComposition(
                    inputProcessor.isComposing(),
                    newSelStart,
                    newSelEnd,
                    candidatesStart,
                    candidatesEnd
                ));
            if (!abandon && !remoteDesktop && !composesOffScreen
                    && candidatesStart < 0 && inputProcessor.isComposing()) {
                // Editors that never report a composing region (Compose text fields — Google
                // Keep) get the text-based verdict: composing leaves the cursor right after the
                // preedit, so anything else there means the user moved it.
                String preedit = inputProcessor.composingText();
                InputConnection connection = getCurrentInputConnection();
                abandon = CursorMovePolicy.shouldAbandonWithoutRegion(
                    true,
                    newSelStart,
                    newSelEnd,
                    preedit,
                    connection == null || preedit.isEmpty() || !mayReadEditorText()
                        ? null
                        : connection.getTextBeforeCursor(preedit.length(), 0)
                );
            }
            if (abandon) {
                // The user moved the cursor away from the syllable being composed. Settle that
                // syllable where it is — it must not follow the cursor — and start clean, so the
                // next key types at the new position instead of repainting the stale composition.
                finishComposingInEditor();
                inputProcessor.reset();
                if (keyboardView != null) {
                    keyboardView.resetPhoneInterpreters();
                }
            }
            sessionController.updateSelection(sessionController.generation(), reported);
        } catch (RuntimeException crash) {
            // A selection update must never crash the IME and make the keyboard disappear.
            recoverAfterCrash("onUpdateSelection", crash);
        }
    }

    @Override
    public boolean onEvaluateFullscreenMode() {
        return false;
    }

    @Override
    public void onComputeInsets(Insets outInsets) {
        super.onComputeInsets(outInsets);
        applyFloatingInsets(outInsets);
    }

    @Override
    public boolean onEvaluateInputViewShown() {
        super.onEvaluateInputViewShown();
        if (panel != ActivePanel.NONE) {
            // A panel is this IME's own and needs the window even when a physical keyboard hides
            // the keys: the candidates are picked from it, and the code-point pad is the only
            // thing that shows the code being built.
            return true;
        }
        // Hide the on-screen keyboard when a hardware keyboard is usable; input still passes
        // through the service. The mode will be user-configurable once settings land (RFC-0007).
        return SoftKeyboardVisibilityPolicy.shouldShow(
            hasActiveHardwareKeyboard(),
            softKeyboardMode
        );
    }

    private boolean hasActiveHardwareKeyboard() {
        Configuration config = getResources().getConfiguration();
        return config.keyboard != Configuration.KEYBOARD_NOKEYS
            && config.hardKeyboardHidden == Configuration.HARDKEYBOARDHIDDEN_NO;
    }

    void dispatchSafeText(String keyId, String text) {
        String safe = Scalars.sanitizeWellFormed(text);
        if (safe == null || safe.isEmpty()) {
            return;
        }
        dispatchSoftwareInput(ProjectKeyEvent.softwareDown(keyId, SemanticInput.text(safe)));
    }

    /**
     * Package-private rather than private so the instrumentation build can press a key without a
     * finger: this emulator gives an IME window no drawing surface, so the only way to test the
     * soft path end to end is to hand the service the same event a touch would have produced.
     */
    void dispatchSoftwareInput(ProjectKeyEvent event) {
        if (releasingHeldKeys) {
            // A held key let up belongs to the editor it was pressed in. The panels may already be
            // in the state of the view about to be built — the Hanja list just opened — and must
            // neither take the release nor be closed by it (RFC-0014 F1, F3).
            sendToEditor(event);
            return;
        }
        if (codePoint.unicodeEntry != null && codePoint.consumeForUnicodeEntry(event)) {
            return;
        }
        if (phonetic.ipaPanel != null && phonetic.consumeForIpaPanel(event)) {
            return;
        }
        if (notes.consumeForNotepad(event)) {
            return;
        }
        if (edits.splitTextForRemoteDesktop(event)) {
            return;
        }
        hanja.hideHanjaCandidates();
        syncLatinComposer();
        sendToEditor(event);
    }

    private void sendToEditor(ProjectKeyEvent event) {
        // A single misbehaving editor must never crash the IME and make the keyboard vanish.
        try {
            ExecutionResult result = execute(dispatcher.dispatch(event));
            if (result == null || result.isFailure()) {
                showEditorFailure();
            }
        } catch (RuntimeException crash) {
            dispatcher.reset();
            recoverAfterCrash("dispatchSoftwareInput", crash);
        }
    }

    private EditorProfile currentEditorProfile() {
        return editorProfile;
    }

    /**
     * Remembers where a dispatched write should leave the cursor, for an editor that materialises
     * composition. A write whose outcome the editor decides — a raw key, Enter — predicts nothing,
     * and that drops the expectations rather than inventing one (MaterializedCursorMoves).
     */
    private void expectWrittenCursorPositions(
        DispatchResult dispatched,
        EditorBounds before
    ) {
        if (editorProfile == null || !editorProfile.capabilities().isRemoteDesktop()) {
            return;
        }
        // Every action, not only the end of the plan: rewriting a syllable is a delete and then a
        // commit, and the client's buffer reports where its cursor went after each of them. With
        // only the end expected, the delete's own report matched nothing and was read as the user
        // moving the cursor — which settled the syllable and split 자모통 into 자ㅁㅗ통 (owner's
        // report, 2026-09-23).
        EditorBounds walking = before;
        for (KeyAction action : dispatched.actions()) {
            walking = EditorBoundsPredictor.after(walking, java.util.Collections.singletonList(action));
            materializedCursor.expect(
                walking != null && walking.hasSelection() && !walking.hasSelectedText()
                    ? walking.selectionStart()
                    : -1);
        }
    }

    /**
     * The kana pad's ゛゜小 key: the character before the cursor moves along its cycle — か to が,
     * は through ば to ぱ, a vowel to its small form. Nothing before the cursor, or a character
     * with no cycle, does nothing, like a drag at an empty guide cell. The notepad's text is
     * edited the same way when a note is open.
     */
    private void applyKanaModifier() {
        if (notes.isWriting()) {
            String last = notes.notepad.lastCharacter();
            String turned = last != null && last.length() == 1
                ? KanaFlick.modified(last.charAt(0)) : null;
            if (turned != null) {
                notes.notepad.deleteBackward();
                notes.notepad.type(turned);
            }
            return;
        }
        InputConnection ic = getCurrentInputConnection();
        if (ic == null || !mayReadEditorText()) {
            return;
        }
        CharSequence before;
        try {
            before = ic.getTextBeforeCursor(1, 0);
        } catch (RuntimeException ignored) {
            // A misbehaving editor must never crash the keyboard.
            return;
        }
        if (before == null || before.length() != 1) {
            return;
        }
        String turned = KanaFlick.modified(before.charAt(0));
        if (turned == null) {
            return;
        }
        // Checked: a refused delete commits nothing, and the batch always closes (review R02).
        TextReplacement.replace(new InputConnectionEditorBridge(ic), 1, turned);
    }

    /** The Latin composer the current letter layout wants, or null for none. */
    LatinComposer wantedLatinComposer() {
        if (keyboardView == null) {
            return null;
        }
        switch (keyboardView.letterLayoutId()) {
            case VI_TELEX:
                return telex;
            case JA_ROMAJI:
                return romaji;
            default:
                // The physical layout's own, when it has dead keys.
                return hardware.deadKeyComposer();
        }
    }

    /**
     * Hands the letter keys to the Telex composer while the Vietnamese layout is up and takes
     * them back otherwise. The switch itself commits whatever the outgoing composer had, so a
     * half-made word is not left behind as composing text the next layout cannot finish.
     */
    void syncLatinComposer() {
        // The hardware mapper follows the layout even when the composers do not change —
        // switching to Persian swaps a physical keyboard's letters without touching them.
        hardware.applyHardwareMode();
        LatinComposer wanted = wantedLatinComposer();
        LatinComposer current = inputProcessor.latinComposer();
        if (wanted == current) {
            return;
        }
        if (current != null && current.isComposing()) {
            ExecutionResult result = execute(dispatcher.dispatch(
                ProjectKeyEvent.softwareDown("layout.switch", SemanticInput.flush())));
            if (result == null || result.isFailure()) {
                current.reset();
            }
        }
        inputProcessor.setLatinComposer(wanted);
    }

    /**
     * A panel kept in a field outlives the frame it was shown in. Every rebuild of the input view
     * — the other panel opened, the screen turned — puts it into a new frame, and Android refuses
     * a view that still has a parent: that refusal was issue #12's crash.
     */
    static <T extends View> T detached(T view) {
        android.view.ViewParent parent = view.getParent();
        if (parent instanceof android.view.ViewGroup) {
            ((android.view.ViewGroup) parent).removeView(view);
        }
        return view;
    }

    /**
     * In floating mode the IME window covers the screen but only the panel may take touches, and
     * the app underneath must not be resized for it. Returns false when the mode is off.
     */
    private boolean applyFloatingInsets(Insets outInsets) {
        if (!floatingMode || floatingFrame == null) {
            return false;
        }
        android.graphics.Rect panel = floatingFrame.panelBounds();
        if (panel.isEmpty()) {
            return false;
        }
        // The panel's bounds are its own; the region Android wants is the window's. They differ
        // by whatever sits above the input view — the composing strip, when a terminal is up —
        // and without this the floating keyboard answers touches that high above itself.
        int[] atWindow = new int[2];
        floatingFrame.getLocationInWindow(atWindow);
        panel.offset(atWindow[0], atWindow[1]);
        outInsets.touchableInsets = Insets.TOUCHABLE_INSETS_REGION;
        outInsets.touchableRegion.set(panel);
        // The editor keeps its full height: a floating keyboard covers the app rather than
        // pushing it, which is the point of being able to move it out of the way.
        int windowBottom = atWindow[1] + floatingFrame.getHeight();
        outInsets.contentTopInsets = windowBottom;
        outInsets.visibleTopInsets = windowBottom;
        return true;
    }

    void showFunctionToast(String text) {
        try {
            if (functionToast != null) {
                functionToast.cancel();
            }
            functionToast = Toast.makeText(this, text, Toast.LENGTH_SHORT);
            functionToast.show();
        } catch (RuntimeException ignored) {
            // A toast failure must never affect input.
        }
    }

    @SuppressWarnings("deprecation")
    private InputMethodSubtype currentSubtype() {
        InputMethodManager manager = Compat.systemService(
            this, Context.INPUT_METHOD_SERVICE, InputMethodManager.class);
        return manager == null ? null : manager.getCurrentInputMethodSubtype();
    }

    @SuppressWarnings("deprecation")
    static boolean isKoreanSubtype(InputMethodSubtype subtype) {
        if (subtype == null) {
            return false;
        }
        String languageTag = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N
            ? subtype.getLanguageTag()
            : null;
        if (languageTag == null || languageTag.isEmpty()) {
            languageTag = subtype.getLocale().replace('_', '-');
        }
        return "ko".equals(Compat.languageOf(languageTag));
    }

    ExecutionResult execute(DispatchResult result) {
        if (!sessionActive) {
            return null;
        }
        try {
            EditorBounds predicted = EditorBoundsPredictor.after(
                sessionController.workingBounds(),
                result.actions()
            );
            TransitionPlan<ScaffoldSessionState> plan = sessionController.plan(
                result,
                ScaffoldSessionState.EMPTY,
                predicted
            );
            EditorBounds before = sessionController.workingBounds();
            expectWrittenCursorPositions(result, before);
            ExecutionResult executed = sessionController.execute(plan, this::currentEndpoint);
            if (executed == null
                    || (executed.outcome() != ExecutionResult.Outcome.DISPATCHED
                        && executed.outcome() != ExecutionResult.Outcome.NO_EDITOR_ACTIONS)) {
                if (editorProfile != null && editorProfile.capabilities().isRemoteDesktop()) {
                    materializedCursor.reset();
                }
            }
            forgetWhatWasNotWritten(executed);
            armIdleSyllableSettle();
            strip.updateComposingStrip();
            tellTheKeysWhatComesNext();
            return executed;
        } catch (RuntimeException crash) {
            // The keyboard must survive any single bad editor interaction.
            recoverAfterCrash("execute", crash);
            return null;
        }
    }

    /**
     * Keeps the composer's record of what it wrote honest where composition is materialised as
     * commits (MaterializedCompositionPolicy). A plan the editor refused leaves that record
     * claiming characters that are not on screen, and since only the difference is ever sent,
     * the claim survives and the next syllable takes back text it never wrote.
     */
    private void forgetWhatWasNotWritten(ExecutionResult executed) {
        if (MaterializedCompositionPolicy.shouldForgetWhatWasWritten(
                editorProfile != null && editorProfile.capabilities().deleteByKeyEvents(),
                executed == null ? null : executed.outcome())) {
            inputProcessor.forgetMaterialized();
        }
    }

    /**
     * Starts (or restarts) the wait after which a syllable being built in an editor that
     * materialises composition is let go of — see {@link IdleSyllableSettle}. Every key resets
     * the wait, so it only ever expires in a pause.
     */
    private void armIdleSyllableSettle() {
        mainHandler.removeCallbacks(settleIdleSyllable);
        if (IdleSyllableSettle.shouldArm(
                editorProfile != null
                    && editorProfile.capabilities().deleteByKeyEvents()
                    && !editorProfile.capabilities().composesOffScreen(),
                inputProcessor.isComposing())) {
            mainHandler.postDelayed(settleIdleSyllable, IdleSyllableSettle.DELAY_MS);
        }
    }

    /**
     * The syllable has waited long enough. Nothing is written — in these editors its characters
     * are already on the far side — this keyboard only stops claiming it may take them back, so a
     * cursor moved where no report reaches us (a click in a remote desktop, Termux's own arrows)
     * cannot drag the syllable to the new place.
     */
    private final Runnable settleIdleSyllable = () -> {
        if (!sessionActive || !inputProcessor.isComposing()) {
            return;
        }
        inputProcessor.reset();
        strip.showComposingStrip("");
        if (keyboardView != null) {
            keyboardView.resetPhoneInterpreters();
        }
    };

    /**
     * The character before the cursor, for a 나랏글 transformation arriving with nothing
     * composing. Null when there is no connection or the editor cannot say (terminals).
     */
    private CharSequence characterBeforeCursor() {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null || !mayReadEditorText()) {
            return null;
        }
        try {
            CharSequence selected = ic.getSelectedText(0);
            if (selected != null && selected.length() > 0) {
                // Turning one character over a selection would delete the selection (RFC-0018 L8).
                return null;
            }
            return ic.getTextBeforeCursor(1, 0);
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    private EditorEndpoint currentEndpoint() {
        InputConnection inputConnection = getCurrentInputConnection();
        if (inputConnection == null) {
            return null;
        }
        return EditorEndpoint.of(
            sessionController.generation(), new InputConnectionEditorBridge(inputConnection));
    }

    boolean usesRawKeyCompatibility() {
        return editorProfile.capabilities().deletionMode()
            == EditorCapabilities.DeletionMode.RAW_KEY;
    }

    private static EditorBounds initialBounds(EditorInfo editorInfo) {
        if (editorInfo == null
            || editorInfo.initialSelStart < 0
            || editorInfo.initialSelEnd < 0) {
            return EditorBounds.unknown();
        }
        return EditorBounds.of(
            editorInfo.initialSelStart,
            editorInfo.initialSelEnd,
            -1,
            -1
        );
    }

    private void finishSession() {
        mainHandler.removeCallbacks(settleIdleSyllable);
        if (sessionActive) {
            sessionController.finish();
            sessionActive = false;
        }
        inputProcessor.reset();
        strip.showComposingStrip("");
        editorProfile = EditorProfile.unsupported();
        // A key held when the field goes is a key this keyboard will never hear the up for
        // (review R17): it must not arm the arrows of the next field.
        heldHardware.clear();
        phonetic.keysOwnedByIpaPanel.clear();
        consumedServiceKeys.clear();
        clipGuard.onField(false, android.os.SystemClock.uptimeMillis());
        if (editorFailureToast != null) {
            editorFailureToast.cancel();
            editorFailureToast = null;
        }
    }

    static boolean shouldDelegateHandled(
        DispatchResult dispatch,
        ExecutionResult execution
    ) {
        return dispatch.isHandled()
            && (execution == null
                || (execution.outcome() == ExecutionResult.Outcome.NOT_DISPATCHED
                    && !execution.remoteMutationMayHaveOccurred()));
    }

    static boolean mustBlockDelegation(ExecutionResult execution) {
        return execution != null
            && execution.isFailure()
            && execution.remoteMutationMayHaveOccurred();
    }

    void showFailureIfNeeded(ExecutionResult execution) {
        if (execution != null && execution.isFailure()) {
            showEditorFailure();
        }
    }

    void showEditorFailure() {
        if (editorFailureToast != null) {
            editorFailureToast.cancel();
        }
        editorFailureToast = Toast.makeText(
            this,
            R.string.editor_unavailable,
            Toast.LENGTH_SHORT
        );
        editorFailureToast.show();
    }

    protected final long observedSessionGeneration() {
        return sessionController.generation();
    }

    protected final boolean isObservedSessionActive() {
        return sessionActive;
    }

    protected final SynchronizationState observedSynchronizationState() {
        return sessionController.syncState();
    }

    protected final int observedPendingExpectationCount() {
        return sessionController.pendingExpectationCount();
    }

    boolean isComposingForTest() {
        return inputProcessor.isComposing();
    }

    ReteKeyboardView keyboardViewForTest() {
        return keyboardView;
    }

    NotepadView notepadForTest() {
        return notes.notepad;
    }

    ClipboardPanelView clipboardPanelForTest() {
        return clipboard.clipboardPanel;
    }

    IpaPanel ipaPanelForTest() {
        return phonetic.ipaPanel;
    }

    void setIpaPanelForTest(IpaPanel opened) {
        phonetic.openIpaPanel(opened);
    }

    boolean pickFromIpaPanelForTest(String value) {
        return phonetic.pickFromIpaPanel(value);
    }

    ClipHistory clipsForTest() {
        return clipboard.clips;
    }

    StashHistory stashForTest() {
        return clipboard.stash;
    }

    void setEditorPackageForTest(String pkg) {
        editorPackage = pkg;
    }

    void performBarActionForTest(BarAction action) {
        bar.performBarAction(action);
    }

    void detachSystemClipWatcherForTest() {
        android.content.ClipboardManager manager = Compat.systemService(
            this, Context.CLIPBOARD_SERVICE, android.content.ClipboardManager.class);
        if (manager != null) {
            manager.removePrimaryClipChangedListener(clipboard.systemClipChanged);
        }
    }

    boolean invokeServiceActionForTest(String name) {
        switch (name) {
            case "toggleNotepad": notes.toggleNotepad(); return true;
            case "closeNotepad": notes.closeNotepad(); return true;
            case "toggleClipboardPanel": clipboard.toggleClipboardPanel(); return true;
            case "closeClipboardPanel": clipboard.closeClipboardPanel(); return true;
            case "startIpaFind": phonetic.startIpaFind(); return true;
            case "startIpaChart": phonetic.startIpaChart(); return true;
            case "endIpaPanel": phonetic.endIpaPanel(); return true;
            case "startUnicodeEntry": codePoint.startUnicodeEntry(); return true;
            case "endUnicodeEntry": codePoint.endUnicodeEntry(); return true;
            case "handleHanja": hanja.handleHanja(); return true;
            case "hideHanjaCandidates": hanja.hideHanjaCandidates(); return true;
            case "toggleFloatingMode": toggleFloatingMode(); return true;
            case "leaveFloatingMode": leaveFloatingMode(); return true;
            case "cycleTheme": cycleTheme(); return true;
            case "toggleHardwareKorean": hardware.toggleHardwareKorean(); return true;
            default: return false;
        }
    }

    private enum ScaffoldSessionState {
        EMPTY
    }
}
