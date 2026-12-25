package com.retekey.core;

import static com.retekey.core.EditorCalls.guardedCall;
import static com.retekey.core.EditorCalls.guardedTextCall;
import static com.retekey.core.EditorCalls.mutationCall;
import static com.retekey.core.EditorCalls.reasonForOperation;
import static com.retekey.core.EditorCalls.safeCall;

/** The ways one character is taken back, from the one an editor does best to the last resort. */
final class EditorDeletes {
    private EditorDeletes() {
    }

    /**
     * Deletes {@code count} characters in a terminal by committing its own erase character, DEL
     * (0x7f) — the exact byte Termux's Backspace key sends.
     *
     * <p>A backspace key event reaches the same bytes, but it travels the view's input-event
     * queue while committed text is written to the terminal at once. A syllable redrawn as it
     * grows is a take-back followed by a commit in one plan, and the commit overtook the key:
     * under the emulator, 0 of 11 eight-syllable words reached Termux intact (issue #7). On the
     * text channel the erase cannot be reordered against the syllable that follows it. A lone
     * Backspace the user presses still goes out as a key event (executeRawCompatibility): nothing
     * follows it in its plan, and a real key lets the terminal choose its own erase byte.
     */
    static ActionExecution executeTerminalErase(EditorEndpoint endpoint, int count) {
        EditorBridge bridge = endpoint.bridge();
        StringBuilder erase = new StringBuilder(count);
        for (int i = 0; i < count; i++) {
            erase.append((char) 0x7f);
        }
        String text = erase.toString();
        EditorCallResult result = guardedCall(endpoint, () -> bridge.commitText(text, 1));
        return result.isSucceeded()
            ? ActionExecution.dispatched(1, 1)
            : ActionExecution.failure(reasonForOperation(result), 1, !result.isStaleSession());
    }

    /**
     * Takes the characters before the cursor back into composition and replaces them, without
     * deleting anything.
     *
     * <p>The three-step way — clear the composition, delete a character, compose again — asks the
     * editor to be right about three calls in a row, and an editor that is not loses the character
     * before the cursor: 나랏글's ㅈ (ㅅ plus a stroke) was taking the syllable before it with it in
     * one app (owner's report, 2026-09-17). Where the editor can mark a region, one call replaces
     * all three; where it cannot — it says so by refusing — the old way still runs.
     */
    static ActionExecution executeRecompose(
        EditorEndpoint endpoint,
        KeyAction action,
        EditorBounds bounds
    ) {
        EditorBridge bridge = endpoint.bridge();
        int end = bounds.selectionEnd();
        int start = end - action.recentCount();
        int ops = 0;
        if (start >= 0 && !bounds.hasSelectedText()) {
            EditorCallResult region = guardedCall(
                endpoint, () -> bridge.setComposingRegion(start, end));
            ops++;
            if (region.isStaleSession()) {
                return ActionExecution.failure(
                    ExecutionResult.Reason.SESSION_CHANGED_DURING_EXECUTION, ops, false);
            }
            if (region.kind() == EditorCallResult.Kind.RUNTIME_FAILURE) {
                return ActionExecution.failure(
                    ExecutionResult.Reason.OPERATION_RUNTIME_FAILURE, ops, true);
            }
            if (region.isSucceeded()) {
                EditorCallResult set = guardedCall(
                    endpoint, () -> bridge.setComposingText(action.text(), 1));
                ops++;
                return set.isSucceeded()
                    ? ActionExecution.dispatched(1, ops)
                    : ActionExecution.failure(reasonForOperation(set), ops, true);
            }
        }
        // No region to mark, or the editor would not mark it: clear, delete, compose again.
        EditorCallResult cleared = guardedCall(endpoint, () -> bridge.setComposingText("", 1));
        ops++;
        if (!cleared.isSucceeded()) {
            return ActionExecution.failure(
                reasonForOperation(cleared), ops, !cleared.isStaleSession());
        }
        // Clearing took the composing part away; what is left to delete is committed text.
        int toDelete = action.recentCount() - action.composingCount();
        if (toDelete > 0) {
            EditorCallResult deleted = guardedCall(
                endpoint, () -> bridge.deleteSurroundingTextInCodePoints(toDelete, 0));
            ops++;
            if (deleted.isRejected()) {
                deleted = guardedCall(
                    endpoint, () -> bridge.deleteSurroundingText(toDelete, 0));
                ops++;
            }
            if (!deleted.isSucceeded()) {
                return ActionExecution.failure(reasonForOperation(deleted), ops, true);
            }
        }
        EditorCallResult set = guardedCall(
            endpoint, () -> bridge.setComposingText(action.text(), 1));
        ops++;
        return set.isSucceeded()
            ? ActionExecution.dispatched(1, ops)
            : ActionExecution.failure(reasonForOperation(set), ops, true);
    }

    static ActionExecution executeRichDelete(
        EditorEndpoint endpoint,
        EditorBounds bounds,
        EditorCapabilities capabilities
    ) {
        EditorBridge bridge = endpoint.bridge();
        if (!capabilities.hasSurroundingText()) {
            // A terminal, with this delete one step of a larger plan (a correction): nothing
            // behind the connection holds text to read back, and a key event here could be
            // overtaken by the commit that follows it — so the erase character goes as text.
            return executeTerminalErase(endpoint, 1);
        }
        if (capabilities.deleteByKeyEvents()) {
            // A remote-desktop editor relays over two pipes — text operations and key events —
            // and the pipes are not ordered against each other: a key-event backspace can land
            // after a text commit that followed it, eating the retyped syllable. When the relay's
            // buffer verifiably holds text, delete over the same text channel every commit takes,
            // so order is preserved; the key event stays the fallback for an unknown, empty, or
            // start-of-field buffer, for a sensitive field (never read), and for a selection,
            // which lives on the far side.
            int priorOperations = 0;
            if (!bounds.hasSelectedText()
                && !capabilities.isSensitive()
                && bounds.selectionStart() != 0) {
                EditorTextResult relayBefore = guardedTextCall(
                    endpoint,
                    () -> bridge.getTextBeforeCursor(1, 0)
                );
                priorOperations++;
                if (relayBefore.kind() == EditorTextResult.Kind.STALE_SESSION) {
                    return ActionExecution.failure(
                        ExecutionResult.Reason.SESSION_CHANGED_DURING_EXECUTION,
                        priorOperations,
                        false
                    );
                }
                if (relayBefore.hasValue() && !relayBefore.value().isEmpty()) {
                    EditorCallResult ordered = guardedCall(
                        endpoint,
                        () -> bridge.deleteSurroundingTextInCodePoints(1, 0)
                    );
                    priorOperations++;
                    if (ordered.isSucceeded()) {
                        return ActionExecution.dispatched(1, priorOperations);
                    }
                    if (ordered.isStaleSession()) {
                        return ActionExecution.failure(
                            ExecutionResult.Reason.SESSION_CHANGED_DURING_EXECUTION,
                            priorOperations,
                            false
                        );
                    }
                    if (!ordered.isRejected()) {
                        return ActionExecution.failure(
                            reasonForOperation(ordered),
                            priorOperations,
                            true
                        );
                    }
                    // The text call was refused: the key event below still deletes remotely.
                }
            }
            return executeRawDeleteFallback(endpoint, priorOperations);
        }
        if (bounds.hasSelectedText()) {
            return mutationCall(guardedCall(endpoint, () -> bridge.commitText("", 1)));
        }

        EditorCallResult codePoint = guardedCall(
            endpoint,
            () -> bridge.deleteSurroundingTextInCodePoints(1, 0)
        );
        if (codePoint.isSucceeded()) {
            return ActionExecution.dispatched(1, 1);
        }
        if (!codePoint.isRejected()) {
            return ActionExecution.failure(
                reasonForOperation(codePoint),
                1,
                !codePoint.isStaleSession()
            );
        }
        if (!capabilities.allowLegacyCodeUnitFallback()
        ) {
            return ActionExecution.failure(
                ExecutionResult.Reason.OPERATION_FALSE,
                1,
                true
            );
        }

        if (capabilities.isSensitive()) {
            return capabilities.allowRawDeleteFallback()
                ? executeRawDeleteFallback(endpoint, 1)
                : ActionExecution.failure(
                    ExecutionResult.Reason.OPERATION_FALSE,
                    1,
                    true
                );
        }

        EditorTextResult textBefore = guardedTextCall(
            endpoint,
            () -> bridge.getTextBeforeCursor(2, 0)
        );
        if (textBefore.kind() == EditorTextResult.Kind.STALE_SESSION) {
            return ActionExecution.failure(
                ExecutionResult.Reason.SESSION_CHANGED_DURING_EXECUTION,
                1,
                false
            );
        }
        if (!textBefore.hasValue()) {
            return capabilities.allowRawDeleteFallback()
                ? executeRawDeleteFallback(endpoint, 2)
                : ActionExecution.failure(
                    ExecutionResult.Reason.INVALID_SURROUNDING_TEXT,
                    2,
                    false
                );
        }
        String text = textBefore.value();
        if (text.isEmpty()) {
            if (bounds.selectionStart() <= 0) {
                // The editor itself confirms what the bounds claimed: nothing sits before the
                // cursor, so a backspace is a no-op, not a failure.
                return ActionExecution.noEffect(2);
            }
            // Empty context contradicting a known nonzero cursor: do not guess.
            return capabilities.allowRawDeleteFallback()
                ? executeRawDeleteFallback(endpoint, 2)
                : ActionExecution.failure(
                    ExecutionResult.Reason.INVALID_SURROUNDING_TEXT,
                    2,
                    false
                );
        }
        if (hasMalformedHighOrInnerLowSurrogate(text)) {
            return capabilities.allowRawDeleteFallback()
                ? executeRawDeleteFallback(endpoint, 2)
                : ActionExecution.failure(
                    ExecutionResult.Reason.INVALID_SURROUNDING_TEXT,
                    2,
                    false
                );
        }
        int unitCount = safeTrailingCodePointUnits(text);
        if (unitCount == 0) {
            return capabilities.allowRawDeleteFallback()
                ? executeRawDeleteFallback(endpoint, 2)
                : ActionExecution.failure(
                    ExecutionResult.Reason.INVALID_SURROUNDING_TEXT,
                    2,
                    false
                );
        }

        EditorCallResult codeUnitDelete = guardedCall(
            endpoint,
            () -> bridge.deleteSurroundingText(unitCount, 0)
        );
        if (codeUnitDelete.isSucceeded()) {
            return ActionExecution.dispatched(1, 3);
        }
        return ActionExecution.failure(
            reasonForOperation(codeUnitDelete),
            3,
            !codeUnitDelete.isStaleSession()
        );
    }

    private static ActionExecution executeRawDeleteFallback(
        EditorEndpoint endpoint,
        int priorOperationCount
    ) {
        EditorBridge bridge = endpoint.bridge();
        EditorCallResult down = guardedCall(endpoint, () -> bridge.sendRawKey(RawEditorKey.of(
            RawKey.BACKSPACE,
            RawEditorKey.Action.DOWN
        )));
        if (down.isStaleSession()) {
            return ActionExecution.failure(
                ExecutionResult.Reason.SESSION_CHANGED_DURING_EXECUTION,
                priorOperationCount,
                false
            );
        }
        EditorCallResult up = safeCall(() -> bridge.sendRawKey(RawEditorKey.of(
            RawKey.BACKSPACE,
            RawEditorKey.Action.UP
        )));
        int operationCount = priorOperationCount + 2;
        if (down.isSucceeded() && up.isSucceeded()) {
            return ActionExecution.dispatched(1, operationCount);
        }
        EditorCallResult primary = down.isSucceeded() ? up : down;
        return ActionExecution.failureWithOffsets(
            reasonForOperation(primary),
            operationCount,
            true,
            down.isSucceeded() ? 1 : 0,
            down.isSucceeded() ? priorOperationCount + 1 : priorOperationCount,
            !down.isSucceeded() && !up.isSucceeded()
                ? reasonForOperation(up)
                : ExecutionResult.Reason.NONE,
            !down.isSucceeded() && !up.isSucceeded()
                ? priorOperationCount + 1
                : -1
        );
    }

    private static boolean hasMalformedHighOrInnerLowSurrogate(String text) {
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (Character.isHighSurrogate(ch)) {
                if (i + 1 >= text.length() || !Character.isLowSurrogate(text.charAt(i + 1))) {
                    return true;
                }
                i++;
            } else if (Character.isLowSurrogate(ch) && i > 0) {
                return true;
            }
        }
        return false;
    }

    private static int safeTrailingCodePointUnits(String text) {
        if (text.length() > 2) {
            return 0;
        }
        char last = text.charAt(text.length() - 1);
        if (Character.isHighSurrogate(last)) {
            return 0;
        }
        if (!Character.isLowSurrogate(last)) {
            return 1;
        }
        if (text.length() == 2 && Character.isHighSurrogate(text.charAt(0))) {
            return 2;
        }
        return 0;
    }
}
