package com.retekey.core;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** The edits a tap on a 12-key Hangul page can mean, for both of its interpreters. */
final class PhoneEdits {
    private PhoneEdits() {
    }

    static List<SemanticInput> addOf(SemanticInput input) {
        return Collections.singletonList(input);
    }

    static List<SemanticInput> replaceWith(SemanticInput input) {
        return new ArrayList<>(Arrays.asList(SemanticInput.deleteForCorrection(), input));
    }

    /**
     * Swaps the vowel on screen for another. A compound one takes two deletes, because the composer
     * decomposes it to the simple vowel it grew from before removing anything.
     */
    static List<SemanticInput> replaceVowel(Integer current, int replacement) {
        List<SemanticInput> edits = new ArrayList<>(3);
        edits.add(SemanticInput.deleteForCorrection());
        if (current != null && HangulTables.isCompoundMedial(current)) {
            edits.add(SemanticInput.deleteForCorrection());
        }
        edits.add(SemanticInput.jamo(SemanticJamo.vowel(replacement)));
        return edits;
    }
}
