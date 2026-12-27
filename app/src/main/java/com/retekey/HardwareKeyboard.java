package com.retekey;

import android.content.SharedPreferences;
import android.view.KeyEvent;
import android.view.inputmethod.InputMethodSubtype;
import java.util.List;
import com.retekey.core.DeadKeyComposer;
import com.retekey.core.DispatchResult;
import com.retekey.core.DubeolsikHardwareMapper;
import com.retekey.core.ExecutionResult;
import com.retekey.core.HardwareSemanticMapper;
import com.retekey.core.KeyRepeatSettings;
import com.retekey.core.LatinComposer;
import com.retekey.core.LatinHardwareMapper;
import com.retekey.core.ModifierChordPolicy;
import com.retekey.core.PersianHardwareMapper;
import com.retekey.core.ProjectKeyEvent;
import com.retekey.core.SemanticInput;
import com.retekey.core.TerminalHardwareKeys;

/**
 * Typing on a physical keyboard: which layout its keys follow, the keys the user bound to a function,
 * and the road from a key event to the composer.
 */
final class HardwareKeyboard {
    private final ReteKeyImeService service;
    private final DeadKeyComposer deadKeys = new DeadKeyComposer();
    HardwareSemanticMapper hardwareMapper = HardwareSemanticMapper.none();

    // Whether physical-keyboard letter keys compose Hangul; toggled by a user-bound 한/영 key and
    // initialised from the current subtype. A bound 한자 key runs the same conversion as the
    // on-screen one.
    private boolean hardwareKoreanMode;
    private List<HardwareKeyBindings.Binding> hanyeongBindings = java.util.Collections.emptyList();
    private List<HardwareKeyBindings.Binding> hanjaBindings = java.util.Collections.emptyList();
    private List<HardwareKeyBindings.Binding> unicodeBindings = java.util.Collections.emptyList();

    HardwareKeyboard(ReteKeyImeService service) {
        this.service = service;
    }

    /**
     * Types a physical key through the same composers as the screen: with the Vietnamese layout
     * up, its letters are Telex too (RFC-0011: one layout definition, both ways in). Answers
     * whether the key was the keyboard's; if not, the framework's default handling gets it.
     */
    boolean composeHardwareKey(int keyCode, KeyEvent event, boolean down) {
        try {
            service.syncLatinComposer();
            ProjectKeyEvent projectEvent =
                KeyEventNormalizer.fromAndroid(keyCode, event, hardwareMapper);
            DispatchResult result = service.dispatcher.dispatch(projectEvent);
            if (result.actions().isEmpty()) {
                if (down && !result.isHandled() && event.getAction() == KeyEvent.ACTION_DOWN
                        && event.getRepeatCount() == 0) {
                    endLatinWordBeforeDelegating(event);
                    endSyllableBeforeDelegating(event);
                }
                return result.isHandled();
            }
            ExecutionResult execution = service.execute(result);
            if (ReteKeyImeService.shouldDelegateHandled(result, execution)) {
                if (down) {
                    service.dispatcher.releaseForDelegation(projectEvent);
                }
                return false;
            }
            if (!result.isHandled() && !ReteKeyImeService.mustBlockDelegation(execution)) {
                return false;
            }
            service.showFailureIfNeeded(execution);
            return true;
        } catch (RuntimeException crash) {
            // As on the screen's keys: one key is lost, not the keyboard (RFC-0018 L1).
            service.dispatcher.reset();
            service.recoverAfterCrash("hardware key", crash);
            return true;
        }
    }

    /**
     * A physical key the Latin composer does not take — space, punctuation, Enter, a digit — is
     * about to go to the editor itself. The word composing must be committed first, or the editor
     * would type after a composing region the next letter then replaces.
     */
    private void endLatinWordBeforeDelegating(KeyEvent event) {
        LatinComposer latin = service.inputProcessor.latinComposer();
        if (latin == null || !latin.isComposing()) {
            return;
        }
        int keyCode = event.getKeyCode();
        boolean printable = event.getUnicodeChar() != 0
            || keyCode == KeyEvent.KEYCODE_ENTER || keyCode == KeyEvent.KEYCODE_TAB;
        if (!printable) {
            return;
        }
        ExecutionResult result = service.execute(service.dispatcher.dispatch(
            ProjectKeyEvent.softwareDown("hardware.flush", SemanticInput.flush())));
        if (result == null || result.isFailure()) {
            latin.reset();
        }
    }

    /** Whether a physical key goes through the dispatcher here (see TerminalHardwareKeys). */
    boolean hardwareThroughComposer() {
        return TerminalHardwareKeys.throughComposer(
            service.usesRawKeyCompatibility(), hardwareMapper != HardwareSemanticMapper.none());
    }

    /**
     * Ends the syllable being built before a physical key goes to an editor that takes
     * composition as commits — a terminal, a remote-desktop window. The syllable is already on
     * the far side; ending it only drops this keyboard's claim on it, so the next jamo does not
     * take back what a Space, an arrow or Enter typed after it (TerminalHardwareKeys).
     */
    void endSyllableBeforeDelegating(KeyEvent event) {
        if (!TerminalHardwareKeys.endSyllableFirst(
                service.editorProfile != null
                    && (service.editorProfile.capabilities().deleteByKeyEvents()
                        || service.editorProfile.capabilities().composesOffScreen()),
                service.inputProcessor.isComposing(),
                event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0,
                KeyEvent.isModifierKey(event.getKeyCode()))) {
            return;
        }
        DispatchResult flushed = service.dispatcher.dispatch(
            ProjectKeyEvent.softwareDown("hardware.flush", SemanticInput.flush()));
        if (flushed.actions().isEmpty()) {
            return;
        }
        ExecutionResult result = service.execute(flushed);
        if (result == null || result.isFailure()) {
            service.inputProcessor.reset();
        }
    }

    void updateHardwareMapper(InputMethodSubtype subtype) {
        hardwareKoreanMode = ReteKeyImeService.isKoreanSubtype(subtype);
        applyHardwareMode();
    }

    /** The composer the physical layout's dead keys need, or null while it has none. */
    LatinComposer deadKeyComposer() {
        return !hardwareKoreanMode && service.keyboardView != null
            && HardwareLayoutTables.hasDeadKeys(
                physicalLayoutFor(service.keyboardView.letterLayoutId())) ? deadKeys : null;
    }

    /** Selects the physical-key mapper for the current Hangul mode and editor kind. */
    void applyHardwareMode() {
        // A terminal gets the same mapper as any editor: its mapped keys are typed through the
        // composer and committed, and the keys no mapper claims still pass straight through
        // (TerminalHardwareKeys). It used to get none, so Korean did nothing there (issue #7).
        if (hardwareKoreanMode) {
            hardwareMapper = DubeolsikHardwareMapper.INSTANCE;
        } else if (service.keyboardView != null
                && (service.keyboardView.letterLayoutId() == KeyboardLayoutId.VI_TELEX
                    || service.keyboardView.letterLayoutId() == KeyboardLayoutId.JA_ROMAJI)) {
            hardwareMapper = LatinHardwareMapper.INSTANCE;
        } else if (service.keyboardView != null
                && service.keyboardView.letterLayoutId() == KeyboardLayoutId.FA_ISIRI) {
            hardwareMapper = PersianHardwareMapper.INSTANCE;
        } else if (service.keyboardView != null
                && HardwareLayoutTables.of(physicalLayoutFor(service.keyboardView.letterLayoutId()))
                    != null) {
            hardwareMapper =
                HardwareLayoutTables.of(physicalLayoutFor(service.keyboardView.letterLayoutId()));
        } else {
            hardwareMapper = HardwareSemanticMapper.none();
        }
    }

    /**
     * The physical layout to use while {@code screenLayout} is on the screen — the user's choice
     * where the language offers one, and otherwise the screen layout itself, which is what the
     * keyboard always did. English is the language that offers one: its three layouts type the
     * same alphabet, so which of them a physical keyboard follows is a preference rather than
     * something the script decides.
     */
    private KeyboardLayoutId physicalLayoutFor(KeyboardLayoutId screenLayout) {
        if (screenLayout == null) {
            return null;
        }
        if (!HardwareLayoutChoice.isChoosable(screenLayout)) {
            return HardwareLayoutChoice.defaultFor(screenLayout);
        }
        return HardwareLayoutChoice.resolve(
            OrientedPrefs.getString(
                service.viewPrefs(),
                HardwareLayoutChoice.prefKey(screenLayout),
                OrientedPrefs.current(service),
                null),
            screenLayout);
    }

    /** Re-reads the user's physical-key shortcuts for 한/영 and 한자 from preferences. */
    void reloadHardwareBindings() {
        SharedPreferences prefs = service.viewPrefs();
        hanyeongBindings = HardwareKeyBindings.parse(
            prefs.getString(HardwareKeyBindings.KEY_HANYEONG,
                HardwareKeyBindings.defaultsFor(HardwareKeyBindings.KEY_HANYEONG)));
        hanjaBindings = HardwareKeyBindings.parse(
            prefs.getString(HardwareKeyBindings.KEY_HANJA,
                HardwareKeyBindings.defaultsFor(HardwareKeyBindings.KEY_HANJA)));
        unicodeBindings = HardwareKeyBindings.parse(
            prefs.getString(HardwareKeyBindings.KEY_UNICODE,
                HardwareKeyBindings.defaultsFor(HardwareKeyBindings.KEY_UNICODE)));
        // A physical key held down repeats on the platform's own clock; only the user's on/off
        // choice can carry over from the soft keyboard's auto-repeat setting.
        service.dispatcher.setHardwareRepeatEnabled(
            prefs.getBoolean(KeyRepeatSettings.KEY_ENABLED, KeyRepeatSettings.DEFAULT_ENABLED));
    }

    /**
     * Whether the settings screen is waiting for the user to press a shortcut. While it is, every
     * physical key belongs to that screen: a bound key would otherwise run its function instead of
     * being registered, and the screen would see only the modifier let up afterwards.
     */
    boolean settingsIsCapturingAShortcut() {
        return HardwareKeyBindings.isCapturing();
    }

    private static int pressedMods(KeyEvent event) {
        int meta = event.getMetaState();
        return HardwareKeyBindings.modsOf(
            (meta & KeyEvent.META_SHIFT_ON) != 0,
            (meta & KeyEvent.META_CTRL_ON) != 0,
            (meta & KeyEvent.META_ALT_ON) != 0,
            (meta & KeyEvent.META_META_ON) != 0);
    }

    /** Whether the right Alt itself is AltGr under this layout, and so no key for the app. */
    boolean isAltGrKey(int keyCode) {
        return keyCode == KeyEvent.KEYCODE_ALT_RIGHT && hardwareMapper.hasAltGr();
    }

    /** Whether AltGr is held on a key the layout has, which types rather than being a chord. */
    boolean isAltGrTyping(int keyCode, KeyEvent event) {
        return KeyEventNormalizer.isAltGr(event, hardwareMapper)
            && hardwareMapper.claims(KeyEventNormalizer.stableKeyId(keyCode, event, hardwareMapper));
    }

    /** Whether the AltGr layer has nothing on this key: it types nothing, and is not Alt+key. */
    boolean isEmptyAltGr(int keyCode, KeyEvent event) {
        return isAltGrTyping(keyCode, event) && hardwareMapper.mapAltGr(
            KeyEventNormalizer.stableKeyId(keyCode, event, hardwareMapper),
            event.isShiftPressed(), event.isCapsLockOn()) == null;
    }

    boolean isPersianShiftSpaceOverride(int keyCode, KeyEvent event) {
        return !hardwareKoreanMode
            && hardwareMapper == PersianHardwareMapper.INSTANCE
            && keyCode == KeyEvent.KEYCODE_SPACE
            && event != null
            && pressedMods(event) == HardwareKeyBindings.MOD_SHIFT;
    }

    boolean isBoundFunctionKey(int keyCode, KeyEvent event) {
        int mods = pressedMods(event);
        return HardwareKeyBindings.matches(hanyeongBindings, keyCode, mods)
            || HardwareKeyBindings.matches(hanjaBindings, keyCode, mods)
            || HardwareKeyBindings.matches(unicodeBindings, keyCode, mods);
    }

    /** Runs the 한/영 or 한자 action for a matching physical key; returns true when it acted. */
    boolean handleHardwareFunctionKey(int keyCode, KeyEvent event) {
        int mods = pressedMods(event);
        if (HardwareKeyBindings.matches(hanyeongBindings, keyCode, mods)) {
            toggleHardwareKorean();
            return true;
        }
        if (HardwareKeyBindings.matches(unicodeBindings, keyCode, mods)) {
            service.codePoint.startUnicodeEntry();
            return true;
        }
        if (HardwareKeyBindings.matches(hanjaBindings, keyCode, mods)) {
            service.hanja.handleHanja();
            return true;
        }
        return false;
    }

    /**
     * Flips physical-keyboard Hangul composing on/off, finalising any half-formed syllable.
     * Package-private so the instrumentation build can switch modes without a bound 한/영 key.
     */
    void toggleHardwareKorean() {
        service.finishComposingInEditor();
        service.inputProcessor.reset();
        service.dispatcher.reset();
        hardwareKoreanMode = !hardwareKoreanMode;
        applyHardwareMode();
        if (ScreenTheme.namesLayout(service)) {
            service.showFunctionToast(service.getString(
            hardwareKoreanMode ? R.string.mode_korean : R.string.mode_english));
        }
    }

    /** Modifier keys and Ctrl/Alt/Meta chords are app shortcuts; the IME must not consume them. */
    static boolean passThroughChord(KeyEvent event) {
        return ModifierChordPolicy.passThroughToApp(
            KeyEvent.isModifierKey(event.getKeyCode()),
            event.isCtrlPressed(),
            event.isAltPressed(),
            event.isMetaPressed()
        );
    }
}
