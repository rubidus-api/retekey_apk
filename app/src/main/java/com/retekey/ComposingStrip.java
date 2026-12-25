package com.retekey;

import android.view.View;

/**
 * Where a syllable is shown while an editor that cannot show it is being typed into.
 */
final class ComposingStrip {
    private final ReteKeyImeService service;
    ComposingStripView composingStrip;
    private boolean composingStripShown;

    ComposingStrip(ReteKeyImeService service) {
        this.service = service;
    }

    /**
     * Puts the syllable being built on the keyboard's own strip, and takes the strip away again
     * when there is nothing to show. Android keeps the candidates view on screen even while the
     * keyboard itself is hidden, which is what makes this work with a plugged-in keyboard.
     */
    void showComposingStrip(String text) {
        boolean show = text != null && !text.isEmpty();
        if (service.floatingFrame != null) {
            // A floating keyboard on screen shows it in its own bar instead (see
            // FloatingKeyboardFrame#setComposingText); the strip is for when there is no panel.
            boolean onTheBar = service.floatingMode && service.isInputViewShown();
            service.floatingFrame.setComposingText(onTheBar ? text : "");
            if (onTheBar) {
                show = false;
            }
        }
        if (composingStrip != null) {
            composingStrip.showComposing(text);
        }
        // Only a change is passed on. Hiding the candidates view also hides the whole window when
        // no keyboard was asked for, which with a plugged-in keyboard would take the Hanja panel
        // or the code-point pad down with it on every field this keyboard enters.
        if (show == composingStripShown) {
            return;
        }
        composingStripShown = show;
        try {
            service.setCandidatesViewShown(show);
            if (show) {
                revealCandidatesArea();
            }
        } catch (RuntimeException tornDown) {
            // No window to show it in; the strip reappears with the next session.
        }
    }

    /**
     * Makes every view around the strip visible. The framework sets the area that holds the
     * candidates view to the candidates' visibility when the window is laid out, and
     * setCandidatesViewShown later changes only the candidates frame inside it — so a strip shown
     * after the keyboard came up stayed inside a hidden area. On a phone that is a strip nobody can
     * see (reported against 0.1.169, both phones, docked and floating).
     */
    private void revealCandidatesArea() {
        if (composingStrip == null || service.getWindow() == null
                || service.getWindow().getWindow() == null) {
            return;
        }
        View decor = service.getWindow().getWindow().getDecorView();
        android.view.ViewParent parent = composingStrip.getParent();
        while (parent instanceof View && parent != decor) {
            View area = (View) parent;
            if (area.getVisibility() != View.VISIBLE) {
                area.setVisibility(View.VISIBLE);
            }
            parent = area.getParent();
        }
    }

    /** Refreshes the strip from the composer after a write, for an off-screen editor only. */
    void updateComposingStrip() {
        if (service.editorProfile != null && service.editorProfile.capabilities().composesOffScreen()) {
            showComposingStrip(service.inputProcessor.composingText());
        }
    }
}
