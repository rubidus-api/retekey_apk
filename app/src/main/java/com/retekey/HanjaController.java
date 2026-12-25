package com.retekey;

import android.view.KeyEvent;
import android.view.inputmethod.InputConnection;
import java.util.ArrayList;
import java.util.List;
import com.retekey.core.SpecialCharTable;
import com.retekey.core.TextReplacement;
import com.retekey.core.UnicodeEntry;

/**
 * Hanja conversion: what is read before the cursor, the list of candidates, and the replacement of
 * the reading by the one picked.
 */
final class HanjaController {
    private final ReteKeyImeService service;
    private static final int HANJA_LOOKBEHIND = 8;

    /** The candidate list while it is up, living in a floating panel of its own. */
    HanjaCandidatesView hanjaView;
    String pendingReading;
    List<HanjaCandidatesView.Item> pendingCandidates;
    private boolean pendingFromSelection;
    private int pendingDeleteLength;

    /** The text the candidates were offered for, and the session they were offered in. */
    String pendingSource;
    private long pendingGeneration;

    HanjaController(ReteKeyImeService service) {
        this.service = service;
    }

    /** The candidate view of the panel on its way to the screen, Hanja or phonetic. */
    void buildCandidatesView(Runnable dismiss) {
        hanjaView = new HanjaCandidatesView(service);
        hanjaView.setOnPick(value -> {
            if (!service.phonetic.pickFromIpaPanel(value)) {
                commitHanja(value);
            }
        });
        hanjaView.setOnDismiss(dismiss::run);
        hanjaView.show(pendingReading, pendingCandidates);
    }

    void handleHanja() {
        InputConnection ic = service.getCurrentInputConnection();
        if (ic == null || !service.mayReadEditorText()) {
            return;
        }
        MappedHanjaTable dictionary = HanjaDictionary.get(service);
        // A live selection converts in place, in whichever direction its script implies.
        CharSequence selection = null;
        try {
            selection = ic.getSelectedText(0);
        } catch (RuntimeException ignored) {
            // Some editors refuse selection reads; fall through to the cursor path.
        }
        if (selection != null && selection.length() > 0 && selection.length() <= 16) {
            if (convertFromSelection(dictionary, selection.toString())) {
                return;
            }
            hideHanjaCandidates();
            return;
        }
        // Otherwise convert what is before the cursor. Finish any composing first so the syllable is
        // committed text we can read back and replace.
        service.finishComposingInEditor();
        service.inputProcessor.reset();
        CharSequence before = null;
        try {
            before = ic.getTextBeforeCursor(HANJA_LOOKBEHIND, 0);
        } catch (RuntimeException ignored) {
            // Some editors refuse surrounding-text reads; treat as empty instead of crashing.
        }
        if (before == null || before.length() == 0) {
            hideHanjaCandidates();
            return;
        }
        String text = before.toString();
        int lastCodePoint = text.codePointBefore(text.length());
        if (lastCodePoint <= 0xFFFF && SpecialCharTable.hasCandidates((char) lastCodePoint)) {
            // A consonant on its own, then the Hanja key: the special characters that consonant
            // has stood for since the KS X 1001 tables. ㅁ the general symbols, ㅅ the Greek
            // alphabet, ㅇ the circled numbers — the convention every Korean IME has carried.
            pendingFromSelection = false;
            pendingDeleteLength = 1;
            pendingSource = String.valueOf((char) lastCodePoint);
            showHanjaCandidates(String.valueOf((char) lastCodePoint),
                codePointItems(SpecialCharTable.candidatesFor((char) lastCodePoint)));
        } else if (HanjaTable.isHangul(lastCodePoint)) {
            HanjaTable.Match match = dictionary.longestSuffixMatch(text, HANJA_LOOKBEHIND);
            if (match == null) {
                hideHanjaCandidates();
                return;
            }
            pendingFromSelection = false;
            pendingDeleteLength = match.length;
            pendingSource = text.substring(text.length() - match.length);
            showHanjaCandidates(match.reading, forwardItems(match.candidates));
        } else if (HanjaTable.isHanja(lastCodePoint)) {
            HanjaTable.Match match = dictionary.longestSuffixReverseMatch(text, HANJA_LOOKBEHIND);
            if (match == null) {
                hideHanjaCandidates();
                return;
            }
            pendingFromSelection = false;
            pendingDeleteLength = match.length;
            pendingSource = text.substring(text.length() - match.length);
            showHanjaCandidates(match.reading, reverseItems(match.candidates));
        } else {
            hideHanjaCandidates();
        }
    }

    /** Converts a selection: Hangul → Hanja, or Hanja → Hangul. Returns false when nothing matches. */
    private boolean convertFromSelection(MappedHanjaTable dictionary, String selection) {
        int lastCodePoint = selection.codePointBefore(selection.length());
        if (HanjaTable.isHangul(lastCodePoint)) {
            List<String> candidates = dictionary.candidates(selection);
            if (candidates.isEmpty()) {
                return false;
            }
            pendingFromSelection = true;
            pendingDeleteLength = 0;
            pendingSource = selection;
            showHanjaCandidates(selection, forwardItems(candidates));
            return true;
        }
        if (HanjaTable.isHanja(lastCodePoint)) {
            List<String> readings = dictionary.readings(selection);
            if (readings.isEmpty()) {
                return false;
            }
            pendingFromSelection = true;
            pendingDeleteLength = 0;
            pendingSource = selection;
            showHanjaCandidates(selection, reverseItems(readings));
            return true;
        }
        return false;
    }

    /** Hanja candidates with their 훈음 gloss (한글 → 한자). */
    private List<HanjaCandidatesView.Item> forwardItems(List<String> hanja) {
        MappedHanjaTable dictionary = HanjaDictionary.get(service);
        List<HanjaCandidatesView.Item> items = new ArrayList<>(hanja.size());
        for (String candidate : hanja) {
            items.add(new HanjaCandidatesView.Item(candidate, dictionary.gloss(candidate)));
        }
        return items;
    }

    /**
     * Candidates glossed with their code point. A symbol has no reading to show beside it, and
     * the number is the one thing about it worth knowing — it is what you would look it up by,
     * and what you would type it by on the Unicode key.
     */
    private List<HanjaCandidatesView.Item> codePointItems(List<String> characters) {
        List<HanjaCandidatesView.Item> items = new ArrayList<>(characters.size());
        for (String character : characters) {
            items.add(new HanjaCandidatesView.Item(character, UnicodeEntry.labelOf(character)));
        }
        return items;
    }

    /** Reading candidates for reverse conversion (한자 → 한글); no gloss. */
    private List<HanjaCandidatesView.Item> reverseItems(List<String> readings) {
        List<HanjaCandidatesView.Item> items = new ArrayList<>(readings.size());
        for (String reading : readings) {
            items.add(new HanjaCandidatesView.Item(reading, null));
        }
        return items;
    }

    /**
     * Replaces the source reading with the chosen Hanja and hides the strip. The reading is
     * replaced only if it is still where it was when the candidates were offered — same session,
     * same text before the cursor or same selection — so a pick made after the cursor moved or the
     * field changed deletes nothing it was not offered for; and the delete is checked, so a
     * refused one does not leave the Hanja beside the reading (review R02).
     */
    private void commitHanja(String hanja) {
        InputConnection ic = service.getCurrentInputConnection();
        try {
            if (ic != null && hanjaSourceStillInPlace(ic)) {
                // With a live selection, commitText replaces it; otherwise it follows the delete.
                TextReplacement.replace(
                    new InputConnectionEditorBridge(ic),
                    pendingFromSelection ? 0 : pendingDeleteLength,
                    hanja);
            }
        } finally {
            hideHanjaCandidates();
        }
    }

    private boolean hanjaSourceStillInPlace(InputConnection ic) {
        if (pendingSource == null || pendingGeneration != service.sessionController.generation()
            || !service.mayReadEditorText()) {
            return false;
        }
        if (!pendingFromSelection) {
            return pendingDeleteLength == pendingSource.length()
                && TextReplacement.stillBeforeCursor(
                    new InputConnectionEditorBridge(ic), pendingSource);
        }
        try {
            CharSequence selected = ic.getSelectedText(0);
            return selected != null && pendingSource.equals(selected.toString());
        } catch (RuntimeException unreadable) {
            return false;
        }
    }

    private void showHanjaCandidates(String reading, List<HanjaCandidatesView.Item> candidates) {
        pendingGeneration = service.sessionController.generation();
        if (service.panel.isHanja() && hanjaView != null) {
            // Already up: a new reading is new contents, not a new panel — rebuilding would make
            // it jump and lose the place the user dragged it to.
            pendingReading = reading;
            pendingCandidates = candidates;
            hanjaView.show(reading, candidates);
            return;
        }
        // Following a docked keyboard the list sits above it; otherwise it floats like the
        // code-point pad, over the document rather than pinned to a keyboard that may be hidden.
        service.showPanel(service.panelPlacement() == PanelPlacement.DOCKED
                ? ActivePanel.HANJA_DOCKED : ActivePanel.HANJA_FLOATING,
            () -> {
                pendingReading = reading;
                pendingCandidates = candidates;
            });
    }

    /** Closes the Hanja list and nothing else: the phonetic search shares its view, not its end. */
    void hideHanjaCandidates() {
        if (service.panel.isHanja()) {
            service.showPanel(ActivePanel.NONE);
        }
    }

    /**
     * While the candidate strip is up, a number key 1–9 picks that candidate, the page keys/arrows
     * turn the page, and Escape dismisses. Returns true when the key was used for the strip.
     */
    boolean handleHanjaSelectionKey(int keyCode) {
        if (hanjaView == null) {
            return false;
        }
        int number = digitFromKeyCode(keyCode);
        if (number >= 1) {
            hanjaView.selectByNumber(number);
            return true;
        }
        switch (keyCode) {
            case KeyEvent.KEYCODE_DPAD_RIGHT:
            case KeyEvent.KEYCODE_PAGE_DOWN:
                hanjaView.nextPage();
                return true;
            case KeyEvent.KEYCODE_DPAD_LEFT:
            case KeyEvent.KEYCODE_PAGE_UP:
                hanjaView.prevPage();
                return true;
            case KeyEvent.KEYCODE_ESCAPE:
                hideHanjaCandidates();
                return true;
            default:
                return false;
        }
    }

    /** Maps a top-row or numpad digit key to 1–9, or -1 when it is not a digit. */
    private static int digitFromKeyCode(int keyCode) {
        if (keyCode >= KeyEvent.KEYCODE_1 && keyCode <= KeyEvent.KEYCODE_9) {
            return keyCode - KeyEvent.KEYCODE_1 + 1;
        }
        if (keyCode >= KeyEvent.KEYCODE_NUMPAD_1 && keyCode <= KeyEvent.KEYCODE_NUMPAD_9) {
            return keyCode - KeyEvent.KEYCODE_NUMPAD_1 + 1;
        }
        return -1;
    }
}
