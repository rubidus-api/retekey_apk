package com.retekey;

import android.view.View;
import com.retekey.core.ControlKey;
import com.retekey.core.KeyModifier;
import com.retekey.core.KeyRepeatSettings;
import com.retekey.core.ProjectKeyEvent;
import com.retekey.core.RawKey;
import com.retekey.core.RawKeyPhase;
import com.retekey.core.SemanticInput;

/**
 * The action bar's side of the service: building the strip, and what each of its slots does.
 */
final class ActionBarController {
    private final ReteKeyImeService service;
    /** The action bar of the view on screen, or null: its latched chords are let up before a swap. */
    ActionBarView actionBar;

    /** The modifiers the action-bar press under the finger was made with, or null between presses. */
    private java.util.Set<KeyModifier> pressModifiers;

    ActionBarController(ReteKeyImeService service) {
        this.service = service;
    }

    /**
     * The keyboard with the action bar above or below it, when the user has asked for one. The bar
     * is a strip of the actions that are not letters — selection, the clipboard, cursor movement —
     * kept visible while typing instead of behind a page change.
     */
    View withActionBar(ReteKeyboardView keyboard) {
        service.pendingBuiltWithBar = service.viewPrefs().getBoolean(
            ActionBarSlots.KEY_ENABLED, ActionBarSlots.DEFAULT_ENABLED);
        if (!service.pendingBuiltWithBar) {
            return keyboard;
        }
        ActionBarPosition position = actionBarPosition(
            service.builtFor != null ? service.builtFor : OrientedPrefs.current(service));
        service.pendingBuiltBarPosition = position;
        ActionBarView bar = new ActionBarView(service);
        actionBar = bar;
        bar.setSlots(ActionBarSlots.parse(
            service.viewPrefs().getString(ActionBarSlots.KEY_SLOTS, null)));
        bar.setRepeatTimings(
            KeyRepeatSettings.clampDelay(service.viewPrefs().getInt(
                KeyRepeatSettings.KEY_DELAY_MS, KeyRepeatSettings.DEFAULT_DELAY_MS)),
            KeyRepeatSettings.clampInterval(service.viewPrefs().getInt(
                KeyRepeatSettings.KEY_INTERVAL_MS, KeyRepeatSettings.DEFAULT_INTERVAL_MS)));
        bar.setListener(new ActionBarView.Listener() {
            @Override
            public void onAction(BarAction action) {
                performBarAction(action);
            }

            @Override
            public void onText(String text) {
                typeBarText(text);
            }

            @Override
            public void onChord(BarSlot slot) {
                sendBarChord(slot, RawKeyPhase.TAP);
            }

            @Override
            public void onPress(boolean down) {
                if (down) {
                    pressModifiers = liveBarModifiers();
                    if (service.keyboardView != null) {
                        service.keyboardView.consumeRawKeyModifiers();
                    }
                } else {
                    pressModifiers = null;
                }
            }

            @Override
            public void onChordLatch(BarSlot slot, boolean down) {
                if (slot.kind() == BarSlot.Kind.BUILT_IN) {
                    // A held modifier built-in: lock the latch, or let it up.
                    ControlKey control = slot.action().modifierOrNull();
                    if (control != null && service.keyboardView != null) {
                        service.keyboardView.setModifierLockFromBar(control, down);
                    }
                    return;
                }
                sendBarChord(slot, down ? RawKeyPhase.HOLD : RawKeyPhase.RELEASE);
            }
        });
        return new ActionBarFrame(service, bar, keyboard, position);
    }

    ActionBarPosition actionBarPosition(ScreenOrientation orientation) {
        return ActionBarPosition.parse(
            OrientedPrefs.getString(service.viewPrefs(), ActionBarPosition.PREF_KEY, orientation, null));
    }

    /** One press on the action bar. */
    /**
     * The modifiers an action-bar key goes out with: the bar's and the keyboard's own toggles, and
     * whatever is held on a physical keyboard. Read once when the finger comes down and kept for
     * the whole press, so every repeat of a held arrow is still Ctrl+arrow.
     */
    private java.util.Set<KeyModifier> barModifiers() {
        return pressModifiers != null ? pressModifiers : liveBarModifiers();
    }

    private java.util.Set<KeyModifier> liveBarModifiers() {
        return BarKeyChord.union(
            service.keyboardView == null ? null : service.keyboardView.rawKeyModifiers(),
            service.heldHardware.held());
    }

    /** Spends one-shot toggles after a bar key used them — unless its press already did. */
    private void spendBarModifiers() {
        if (pressModifiers == null && service.keyboardView != null) {
            service.keyboardView.consumeRawKeyModifiers();
        }
    }

    /**
     * A text slot: what the user wrote, typed as if the keys had been pressed. A single letter or
     * digit under Ctrl, Alt or Meta is that chord instead (BarKeyChord), and Shift capitalises it.
     */
    private void typeBarText(String text) {
        if (text == null || text.isEmpty()) {
            return;
        }
        try {
            java.util.Set<KeyModifier> mods = barModifiers();
            RawKey chord = BarKeyChord.chordKey(text, mods);
            if (chord != null) {
                service.dispatchSoftwareInput(ProjectKeyEvent.softwareDown(
                    "touch.bar.text.chord", SemanticInput.rawKey(chord, mods)));
            } else {
                service.dispatchSoftwareInput(ProjectKeyEvent.softwareDown(
                    "touch.bar.text", SemanticInput.text(BarKeyChord.typed(text, mods))));
            }
            spendBarModifiers();
        } catch (RuntimeException ignored) {
            // A bar press must never crash the keyboard, whatever the editor does with it.
        }
    }

    /**
     * A chord slot: a key with modifiers held, sent once on a tap and left down on a hold.
     *
     * <p>A latched chord is two halves of one press separated by however long the user leaves it
     * that way, which is what makes Shift+arrow selection or a held Ctrl possible from a screen.
     */
    private void sendBarChord(BarSlot slot, RawKeyPhase phase) {
        if (slot == null || slot.key() == null) {
            return;
        }
        try {
            // A tap adds whatever else is down to the slot's own modifiers; the two halves of a
            // latched chord keep to the slot's, so the release matches the press.
            java.util.Set<KeyModifier> mods = phase == RawKeyPhase.TAP
                ? BarKeyChord.union(slot.modifiers(), barModifiers())
                : slot.modifiers();
            service.dispatchSoftwareInput(ProjectKeyEvent.softwareDown(
                "touch.bar.chord",
                SemanticInput.rawKey(slot.key(), mods, phase)));
            if (phase == RawKeyPhase.TAP) {
                spendBarModifiers();
            }
        } catch (RuntimeException ignored) {
            // As above: a chord the editor refuses must not take the keyboard with it.
        }
    }

    /** One press of a slot that is not on the bar: what a held number was set to. */
    void pressSlot(BarSlot slot) {
        switch (slot.kind()) {
            case TEXT:
                typeBarText(slot.text());
                break;
            case CHORD:
                sendBarChord(slot, RawKeyPhase.TAP);
                break;
            default:
                performBarAction(slot.action());
                break;
        }
    }

    void performBarAction(BarAction action) {
        try {
            switch (action) {
                case SELECT_WORD:
                    if (service.notes.isWriting()) {
                        service.notes.flushNotepadComposition();
                        service.notes.notepad.selectWord();
                    } else if (!service.edits.selectWordByRemoteChords()) {
                        service.edits.selectWordAroundCursor();
                    }
                    break;
                case SELECT_ALL:
                    service.edits.performEditCommand(android.R.id.selectAll);
                    break;
                case CUT:
                    service.edits.performEditCommand(android.R.id.cut);
                    service.clipboard.rememberClipSoon();
                    break;
                case COPY:
                    service.edits.performEditCommand(android.R.id.copy);
                    service.clipboard.rememberClipSoon();
                    break;
                case PASTE:
                    service.edits.performEditCommand(android.R.id.paste);
                    break;
                case MOD_CTRL:
                case MOD_META:
                case MOD_ALT:
                case MOD_RCTRL:
                case MOD_RALT:
                case MOD_RSHIFT:
                    if (service.keyboardView != null) {
                        service.keyboardView.tapModifierFromBar(action.modifierOrNull());
                    }
                    break;
                case CLIPBOARD:
                    service.clipboard.toggleClipboardPanel();
                    break;
                case SYMBOLS:
                    if (service.keyboardView != null) {
                        service.keyboardView.showSpecialChars();
                    }
                    break;
                case NOTEPAD:
                    service.notes.toggleNotepad();
                    break;
                default:
                    RawKey key = action.rawKey();
                    if (key != null) {
                        // The bar's arrows, Home/End and the page keys chord with whatever the
                        // keyboard's own Ctrl, Alt, Meta and Shift are holding: they used to be
                        // sent bare, so a locked Shift did nothing to them and Shift+arrow could
                        // not select from the bar at all.
                        // A physical keyboard's held modifiers count too (barModifiers).
                        java.util.Set<KeyModifier> mods = barModifiers();
                        service.dispatchSoftwareInput(ProjectKeyEvent.softwareDown(
                            "touch.bar." + action.stored(),
                            SemanticInput.rawKey(key, mods)));
                        spendBarModifiers();
                    }
                    break;
            }
        } catch (RuntimeException ignored) {
            // A bar press must never crash the keyboard, whatever the editor does with it.
        }
    }
}
