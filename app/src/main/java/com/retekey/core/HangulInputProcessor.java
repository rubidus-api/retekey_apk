package com.retekey.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Lowers semantic input to editor actions through the stateful {@link HangulComposer}. A jamo
 * updates the composing syllable and commits any syllable that closes; other input flushes the
 * composition first so nothing is lost. Its state is the composer, reset at each session boundary
 * by the service.
 */
public final class HangulInputProcessor implements StatelessInputProcessor {
    private final HangulComposer composer = new HangulComposer();
    /** A Latin-script composer (Vietnamese Telex) for the current layout, or null for none. */
    private LatinComposer latin;
    private final Fn.Supplier<EditorProfile> editorProfile;
    private final Fn.Supplier<CharSequence> textBeforeCursor;

    public HangulInputProcessor(Fn.Supplier<EditorProfile> editorProfile) {
        this(editorProfile, () -> null);
    }

    /**
     * @param textBeforeCursor answers the character before the cursor (or null when the editor
     *     cannot say), read only when a 나랏글 transformation arrives with nothing composing.
     */
    public HangulInputProcessor(
        Fn.Supplier<EditorProfile> editorProfile,
        Fn.Supplier<CharSequence> textBeforeCursor
    ) {
        this.editorProfile = Objects.requireNonNull(editorProfile, "editorProfile");
        this.textBeforeCursor = Objects.requireNonNull(textBeforeCursor, "textBeforeCursor");
    }

    /**
     * The composing text this processor has already written into a remote-desktop editor as
     * committed characters. Those editors cannot carry a composing region across to the far
     * machine, so composition is materialised: every update deletes the old syllable by backspace
     * key events — which they always forward — and commits the new one (or just commits the tail
     * when the update only grows). Empty everywhere else; the ordinary composing path is untouched.
     */
    private String materialized = "";

    /**
     * Drops the claim that the materialised text is on screen, for use after a plan that did not
     * reach the editor. The syllable itself is kept, so typing continues; what is dropped is the
     * belief that its characters are already written. The next update therefore commits the whole
     * preedit and takes back nothing — this keyboard must never delete characters it is not sure
     * it wrote. Nothing is sent from here.
     *
     * <p>An ordinary editor needs none of this: every update repaints the whole preedit through
     * setComposingText, so a lost call heals itself. Where composition is materialised as commits
     * only the difference is sent, so a stale belief survives and the next syllable eats the text
     * before it.
     */
    public void forgetMaterialized() {
        materialized = "";
    }

    /** Clears the composing syllable at a session boundary. */
    public void reset() {
        composer.reset();
        if (latin != null) {
            latin.reset();
        }
        materialized = "";
    }

    /**
     * Gives the letter keys to a Latin composer — Vietnamese Telex — or takes them back with null.
     * Switching flushes nothing by itself; the caller commits what was composing first.
     */
    public void setLatinComposer(LatinComposer composer) {
        this.latin = composer;
    }

    public LatinComposer latinComposer() {
        return latin;
    }

    public boolean isComposing() {
        return composer.isComposing() || (latin != null && latin.isComposing());
    }

    /** The text currently composing, for comparing against what sits before the editor's cursor. */
    public String composingText() {
        if (latin != null && latin.isComposing()) {
            return latin.preeditText();
        }
        return composer.preeditText();
    }

    @Override
    public DispatchResult process(SemanticInput input) {
        DispatchResult result = dispatch(input);
        if (composesOffScreen()) {
            return offScreen(result);
        }
        return composeByCommits() ? byCommits(result) : result;
    }

    /** Whether the editor wants composition materialised as commits (remote-desktop clients). */
    private boolean composeByCommits() {
        EditorProfile profile = editorProfile.get();
        return profile != null
            && profile.capabilities().deleteByKeyEvents()
            && !profile.capabilities().composesOffScreen();
    }

    /** Whether the preedit is kept out of the editor entirely — shown on the keyboard's strip. */
    private boolean composesOffScreen() {
        EditorProfile profile = editorProfile.get();
        return profile != null && profile.capabilities().composesOffScreen();
    }

    /**
     * Rewrites a plan for an editor that never sees the preedit: the composing updates are
     * dropped, and only what the composer commits — closed syllables, deletions of text that is
     * already on screen, raw keys — is left. Finishing goes too: a raw-key editor refuses both
     * composing calls, and a plan carrying one that is refused takes the whole plan down with it.
     */
    private DispatchResult offScreen(DispatchResult result) {
        List<KeyAction> out = new ArrayList<>(result.actions().size());
        for (KeyAction action : result.actions()) {
            if (action.kind() == KeyAction.Kind.SET_COMPOSING_TEXT
                    || action.kind() == KeyAction.Kind.FINISH_COMPOSING) {
                continue;
            }
            out.add(action);
        }
        materialized = "";
        return result.isHandled() ? DispatchResult.handled(out) : DispatchResult.delegate(out);
    }

    /**
     * Rewrites a plan for an editor with no usable composing region: a composing-text update
     * becomes backspaces for what was materialised plus a commit of the new text — or just the
     * appended tail when the update only grows — and a commit that begins with the materialised
     * text (the closed syllable, a flush) skips what is already on screen.
     */
    private DispatchResult byCommits(DispatchResult result) {
        List<KeyAction> out = new ArrayList<>(result.actions().size() + 2);
        for (KeyAction action : result.actions()) {
            switch (action.kind()) {
                case SET_COMPOSING_TEXT: {
                    String next = action.text();
                    if (next.startsWith(materialized)) {
                        if (next.length() > materialized.length()) {
                            out.add(KeyAction.commitText(next.substring(materialized.length())));
                        }
                    } else {
                        addDeletes(out, materialized);
                        if (!next.isEmpty()) {
                            out.add(KeyAction.commitText(next));
                        }
                    }
                    materialized = next;
                    break;
                }
                case COMMIT_TEXT: {
                    String text = action.text();
                    if (!materialized.isEmpty() && text.startsWith(materialized)) {
                        if (text.length() > materialized.length()) {
                            out.add(KeyAction.commitText(text.substring(materialized.length())));
                        }
                    } else {
                        addDeletes(out, materialized);
                        out.add(action);
                    }
                    materialized = "";
                    break;
                }
                case FINISH_COMPOSING:
                    // Nothing composing in the editor: the materialised text simply stays.
                    materialized = "";
                    break;
                default:
                    out.add(action);
            }
        }
        return result.isHandled() ? DispatchResult.handled(out) : DispatchResult.delegate(out);
    }

    private static void addDeletes(List<KeyAction> out, String materialized) {
        int count = materialized.codePointCount(0, materialized.length());
        if (count > 0) {
            out.add(KeyAction.deleteRecent(count));
        }
    }

    private DispatchResult dispatch(SemanticInput input) {
        if (input == null) {
            throw new IllegalArgumentException("semantic input must not be null");
        }
        switch (input.kind()) {
            case JAMO:
                return jamo(input.jamo());
            case TEXT:
                if (latin != null && latin.accepts(input.text())) {
                    return latinLetter(input.text());
                }
                return flushThen(KeyAction.commitText(DeadKey.plain(input.text())));
            case DELETE_BACKWARD:
                return delete(input.isCorrection());
            case FLUSH:
                return flushOnly();
            case PRIMARY_ACTION:
                return primaryAction();
            case RAW_KEY:
                return flushThen(
                    KeyAction.rawKey(input));
            case TRANSFORM:
                return transform(input.transform());
            default:
                throw new IllegalStateException("unsupported semantic input: " + input.kind());
        }
    }

    private DispatchResult jamo(SemanticJamo jamo) {
        List<KeyAction> actions = new ArrayList<>(3);
        if (latin != null && latin.isComposing()) {
            actions.add(KeyAction.commitText(latin.flush()));
        }
        HangulComposer.Result result = composer.input(jamo);
        if (!result.commit().isEmpty()) {
            actions.add(KeyAction.commitText(result.commit()));
        }
        // A jamo always leaves something composing.
        actions.add(KeyAction.setComposingText(result.preedit()));
        return DispatchResult.handled(actions);
    }

    /** A letter for the Latin composer: the Hangul syllable, if any, commits first. */
    private DispatchResult latinLetter(String text) {
        List<KeyAction> actions = new ArrayList<>(3);
        String hangul = composer.flush();
        if (!hangul.isEmpty()) {
            actions.add(KeyAction.commitText(hangul));
        }
        LatinComposer.Result result = latin.input(text);
        if (!result.commit.isEmpty()) {
            actions.add(KeyAction.commitText(result.commit));
        }
        // A commit has already taken the composition's place; clearing an empty one is a wasted call.
        if (result.commit.isEmpty() || !result.preedit.isEmpty()) {
            actions.add(KeyAction.setComposingText(result.preedit));
        }
        return DispatchResult.handled(actions);
    }

    private DispatchResult delete(boolean correction) {
        if (latin != null && latin.isComposing()) {
            LatinComposer.Result result = latin.backspace();
            if (result != null && !result.commit.isEmpty()) {
                return DispatchResult.handled(
                    KeyAction.commitText(result.commit),
                    KeyAction.setComposingText(result.preedit));
            }
            return DispatchResult.handled(
                KeyAction.setComposingText(result == null ? "" : result.preedit));
        }
        if (correction) {
            HangulComposer.Result reopened = composer.reopenClosedSyllable();
            if (reopened != null) {
                // Take back the syllable this consonant closed, with the consonant itself, and
                // make the two of them the composition again — the replacement then joins it.
                // One replacement rather than a delete and a rewrite: the delete was landing on
                // the syllable before it in editors that reorder the three calls (owner's report,
                // 2026-09-17: 신재님 lost its 신 the moment ㅈ was made). Where the preedit is not
                // in the editor to begin with — a remote desktop's commits, a terminal's strip —
                // the old three steps are still the only shape those editors understand.
                if (!composeByCommits() && !composesOffScreen()) {
                    return DispatchResult.handled(
                        KeyAction.recomposePrevious(2, 1, reopened.preedit()));
                }
                return DispatchResult.handled(
                    KeyAction.setComposingText(""),
                    KeyAction.deleteBackward(),
                    KeyAction.setComposingText(reopened.preedit())
                );
            }
        }
        HangulComposer.Result result = composer.backspace();
        if (result == null) {
            // Nothing composing: let the editor delete a real character.
            return DispatchResult.handled(KeyAction.deleteBackward());
        }
        // The composer decomposed a jamo; show the shorter composition (empty clears it).
        return DispatchResult.handled(KeyAction.setComposingText(result.preedit()));
    }

    /**
     * A 나랏글 transformation whose interpreter has lost its run — the letter to act on is found
     * on screen instead. Tier one: the composing syllable's trailing jamo. Tier two, when nothing
     * is composing: the character before the cursor, which is replaced and re-opened as a
     * composing syllable so typing continues as if the run had never broken. When neither names a
     * transformable letter the press does nothing, exactly like the interpreter's own no-answer.
     */
    private DispatchResult transform(SemanticInput.Transform kind) {
        int consonant = composer.trailingConsonant();
        if (consonant >= 0) {
            int next = apply(kind, consonant);
            if (next < 0) {
                return DispatchResult.handled();
            }
            return concat(
                delete(true),
                jamo(SemanticJamo.contextualConsonant(next))
            );
        }
        int vowel = composer.trailingVowel();
        if (vowel >= 0) {
            if (kind != SemanticInput.Transform.STROKE) {
                return DispatchResult.handled();
            }
            int next = NaratgeulTransforms.vowelStrokeOf(vowel);
            if (next < 0) {
                return DispatchResult.handled();
            }
            return concat(delete(true), jamo(SemanticJamo.vowel(next)));
        }
        if (composer.isComposing() || (latin != null && latin.isComposing())) {
            return DispatchResult.handled();
        }
        return coldTransform(kind);
    }

    /** Nothing is composing: transform the character before the cursor, and re-open it. */
    private DispatchResult coldTransform(SemanticInput.Transform kind) {
        CharSequence before = textBeforeCursor.get();
        if (before == null || before.length() == 0) {
            return DispatchResult.handled();
        }
        char last = before.charAt(before.length() - 1);

        // A bare consonant jamo: ㄱ becomes ㅋ, and is left composing.
        int bareCho = choIndexOfJamo(last);
        if (bareCho >= 0) {
            int next = apply(kind, bareCho);
            if (next < 0) {
                return DispatchResult.handled();
            }
            HangulComposer.Result reopened = composer.seed(next, -1, -1);
            return replacePrevious(reopened.preedit());
        }

        // A bare vowel jamo: ㅏ becomes ㅑ under 획추가; 쌍자음 has nothing to say to it.
        if (last >= 0x314F && last < 0x314F + HangulTables.JUNG_COUNT) {
            if (kind != SemanticInput.Transform.STROKE) {
                return DispatchResult.handled();
            }
            int next = NaratgeulTransforms.vowelStrokeOf(last - 0x314F);
            if (next < 0) {
                return DispatchResult.handled();
            }
            HangulComposer.Result reopened = composer.seed(-1, next, -1);
            return replacePrevious(reopened.preedit());
        }

        if (last < HangulTables.HANGUL_BASE || last >= HangulTables.HANGUL_BASE
            + HangulTables.CHO_COUNT * HangulTables.JUNG_COUNT * HangulTables.JONG_COUNT) {
            return DispatchResult.handled();
        }
        int offset = last - HangulTables.HANGUL_BASE;
        int cho = offset / (HangulTables.JUNG_COUNT * HangulTables.JONG_COUNT);
        int jung = (offset / HangulTables.JONG_COUNT) % HangulTables.JUNG_COUNT;
        int jong = offset % HangulTables.JONG_COUNT;

        if (jong > 0) {
            // The last letter is the batchim (a compound final's tail): transform it in place.
            int[] split = HangulTables.splitJong(jong);
            int next = apply(kind, split[1]);
            if (next < 0) {
                return DispatchResult.handled();
            }
            int stays = split[0];
            int asJong = stays > 0
                ? HangulTables.combineJong(stays, next)
                : HangulTables.choToJong(next);
            if (asJong > 0) {
                HangulComposer.Result reopened = composer.seed(cho, jung, asJong);
                return replacePrevious(reopened.preedit());
            }
            // The transformed letter cannot be a batchim (ㄸ ㅃ ㅉ, or no compound): the syllable
            // keeps what stays, and the new letter starts the next one — remember the closed
            // syllable so an immediate repeat of 획추가/쌍자음 can re-open and rejoin it.
            String base = String.valueOf(
                HangulTables.compose(cho, jung, stays > 0 ? stays : -1)
            );
            HangulComposer.Result reopened = composer.seed(next, -1, -1);
            composer.rememberClosedSyllable(cho, jung, stays > 0 ? stays : -1);
            return DispatchResult.handled(
                KeyAction.deleteBackward(),
                KeyAction.commitText(base),
                KeyAction.setComposingText(reopened.preedit())
            );
        }

        // No batchim: the last letter is the vowel, and only 획추가 speaks to a vowel.
        if (kind != SemanticInput.Transform.STROKE) {
            return DispatchResult.handled();
        }
        int next = NaratgeulTransforms.vowelStrokeOf(jung);
        if (next < 0) {
            return DispatchResult.handled();
        }
        HangulComposer.Result reopened = composer.seed(cho, next, -1);
        return replacePrevious(reopened.preedit());
    }

    private DispatchResult replacePrevious(String preedit) {
        if (!composeByCommits() && !composesOffScreen()) {
            // A cold transform: the character is committed text, nothing is composing.
            return DispatchResult.handled(KeyAction.recomposePrevious(1, 0, preedit));
        }
        return DispatchResult.handled(
            KeyAction.deleteBackward(),
            KeyAction.setComposingText(preedit)
        );
    }

    private static int apply(SemanticInput.Transform kind, int cho) {
        return kind == SemanticInput.Transform.STROKE
            ? NaratgeulTransforms.strokeOf(cho)
            : NaratgeulTransforms.twinOf(cho);
    }

    /** The choseong index of a bare consonant compatibility jamo, or -1. */
    private static int choIndexOfJamo(char c) {
        for (int i = 0; i < HangulTables.CHO_COUNT; i++) {
            if (HangulTables.choJamo(i).charAt(0) == c) {
                return i;
            }
        }
        return -1;
    }

    private static DispatchResult concat(DispatchResult first, DispatchResult second) {
        List<KeyAction> actions = new ArrayList<>(first.actions().size() + second.actions().size());
        actions.addAll(first.actions());
        actions.addAll(second.actions());
        return DispatchResult.handled(actions);
    }

    /** Everything composing, in either script, as one committed string. */
    private String flushAll() {
        String hangul = composer.flush();
        String word = latin == null ? "" : latin.flush();
        return hangul + word;
    }

    private DispatchResult flushOnly() {
        String flushed = flushAll();
        return flushed.isEmpty()
            ? DispatchResult.handled()
            : DispatchResult.handled(KeyAction.commitText(flushed));
    }

    private DispatchResult flushThen(KeyAction trailing) {
        String flushed = flushAll();
        if (flushed.isEmpty()) {
            return DispatchResult.handled(trailing);
        }
        return DispatchResult.handled(KeyAction.commitText(flushed), trailing);
    }

    private DispatchResult primaryAction() {
        String flushed = flushAll();
        DispatchResult enter = EditorActionPolicy.enter(
            Objects.requireNonNull(editorProfile.get(), "editor profile")
        );
        if (flushed.isEmpty()) {
            return enter;
        }
        List<KeyAction> actions = new ArrayList<>(enter.actions().size() + 1);
        actions.add(KeyAction.commitText(flushed));
        actions.addAll(enter.actions());
        return enter.isHandled()
            ? DispatchResult.handled(actions)
            : DispatchResult.delegate(actions);
    }
}
