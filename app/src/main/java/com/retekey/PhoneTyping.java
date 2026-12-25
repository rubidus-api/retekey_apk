package com.retekey;

import java.util.List;
import com.retekey.core.CheonjiinInterpreter;
import com.retekey.core.MultiTapCycle;
import com.retekey.core.NaratgeulInterpreter;
import com.retekey.core.ProjectKeyEvent;
import com.retekey.core.SemanticInput;

/**
 * The runs of taps a 12-key page is typed with: which key is being tapped again, how far through its
 * letters it is, and the pause that ends the run.
 */
final class PhoneTyping {
    private final ReteKeyboardView view;
    /**
     * How long a 12-key run waits before the next press of the same key starts a new letter rather
     * than cycling. A phone does the same, and it is what lets 삶 be followed by ㅇ — the key that
     * typed the ㅁ before it.
     */
    private static final int MULTI_TAP_TIMEOUT_MS = 800;
    final CheonjiinInterpreter cheonjiin = new CheonjiinInterpreter();
    final NaratgeulInterpreter naratgeul = new NaratgeulInterpreter();

    /** Ends the 12-key multi-tap grouping after a pause, without ending the syllable. */
    final Runnable endMultiTap = () -> {
        cheonjiin.endMultiTap();
        endCycleRun();
    };

    /** The cycling key a run of taps is currently inside, and how far through it that run is. */
    private String cycleKeyId;
    private int cycleIndex = -1;

    PhoneTyping(ReteKeyboardView view) {
        this.view = view;
    }

    /** Types what a flick off a kana key means; a direction with nothing types nothing. */
    void typeKanaFlick(SoftwareKeySpec key, KanaFlick.Key kana,
            CheonjiinInterpreter.Flick direction) {
        String text = KanaFlick.flick(kana, direction);
        if (text == null) {
            view.feedback.playKeyDown();
            return;
        }
        view.send(ProjectKeyEvent.softwareDown(key.stableKeyId(), SemanticInput.text(text)));
        view.resetPhoneInterpreters();
        view.feedback.playKeyDown();
        view.flashChoice(key, text);
    }

    /**
     * Sends a 12-key press through its interpreter, which answers with the edits it means — a jamo,
     * or a backspace and the jamo that replaces it. Returns false for every other key, which the
     * caller then emits itself.
     */
    /** Whether this key holds several characters and cycles through them as it is tapped. */
    static boolean isCycleKey(SoftwareKeySpec key) {
        return key.stableKeyId().startsWith("touch.phone.cycle.");
    }

    /** Forgets which cycling key was mid-run, so the next tap starts its label again. */
    void endCycleRun() {
        cycleKeyId = null;
        cycleIndex = -1;
    }

    /**
     * Types a cycling key. A tap that lands while this same key's run is still open takes back the
     * character it typed and puts the next one in its place; anything else starts the label again.
     */
    private void typeCycle(SoftwareKeySpec key) {
        List<String> characters = MultiTapCycle.charactersOf(key.label());
        boolean runIsOpen = key.stableKeyId().equals(cycleKeyId) && cycleIndex >= 0;
        MultiTapCycle.Step step = MultiTapCycle.press(characters, cycleIndex, runIsOpen);
        emitCycleStep(key, step);
        cycleKeyId = key.stableKeyId();
        cycleIndex = step.index;
        restartMultiTapTimeout();
    }

    /** Types the character a drag picked, and ends the run: a drag chooses rather than cycles. */
    void typeCyclePick(SoftwareKeySpec key, boolean rightwards) {
        emitCycleStep(key, MultiTapCycle.pick(MultiTapCycle.charactersOf(key.label()), rightwards));
        endCycleRun();
        view.removeCallbacks(endMultiTap);
    }

    private void emitCycleStep(SoftwareKeySpec key, MultiTapCycle.Step step) {
        List<SemanticInput> inputs = new java.util.ArrayList<>(2);
        if (step.replacesPrevious) {
            inputs.add(SemanticInput.deleteForCorrection());
        }
        inputs.add(SemanticInput.text(step.character));
        emit(key, inputs);
    }

    boolean emitPhoneKey(SoftwareKeySpec key) {
        if (isCycleKey(key)) {
            // The Hangul run ends — a period is not part of the syllable being spelled — but this
            // key's own run carries on, which is what lets a second tap turn . into ,
            cheonjiin.reset();
            naratgeul.reset();
            typeCycle(key);
            return true;
        }
        String id = key.stableKeyId();
        if (id.startsWith("touch.cheonjiin.")) {
            emit(key, cheonjiin.press(CheonjiinInterpreter.Key.valueOf(
                id.substring("touch.cheonjiin.".length()).toUpperCase(java.util.Locale.ROOT))));
            restartMultiTapTimeout();
            return true;
        }
        if (id.startsWith("touch.naratgeul.")) {
            NaratgeulInterpreter.Key phoneKey = NaratgeulInterpreter.Key.valueOf(
                id.substring("touch.naratgeul.".length()).toUpperCase(java.util.Locale.ROOT));
            java.util.List<SemanticInput> edits = naratgeul.press(phoneKey);
            if (edits.isEmpty() && (phoneKey == NaratgeulInterpreter.Key.STROKE
                || phoneKey == NaratgeulInterpreter.Key.TWIN)) {
                // The run is broken — a restart, a hardware key, a layer switch — but the letter
                // is still on screen. The processor resolves the transform against what is
                // actually there: the composing syllable, or the character before the cursor.
                edits = java.util.Collections.singletonList(SemanticInput.transform(
                    phoneKey == NaratgeulInterpreter.Key.STROKE
                        ? SemanticInput.Transform.STROKE
                        : SemanticInput.Transform.TWIN));
            }
            emit(key, edits);
            return true;
        }
        // Anything else — space, the commit key, a layer key — ends the run, so the next tap on a
        // consonant key types its first letter instead of continuing the one before.
        view.resetPhoneInterpreters();
        return false;
    }

    void emit(SoftwareKeySpec key, java.util.List<SemanticInput> inputs) {
        for (SemanticInput input : inputs) {
            view.send(ProjectKeyEvent.softwareDown(key.stableKeyId(), input));
        }
    }

    void restartMultiTapTimeout() {
        view.removeCallbacks(endMultiTap);
        view.postDelayed(endMultiTap, MULTI_TAP_TIMEOUT_MS);
    }
}
