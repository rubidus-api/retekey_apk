package com.retekey.core;

import static com.retekey.core.EditorCalls.guardedCall;
import static com.retekey.core.EditorCalls.mutationCall;
import static com.retekey.core.EditorCalls.reasonForOperation;
import static com.retekey.core.EditorCalls.safeCall;
import static com.retekey.core.EditorDeletes.executeRecompose;
import static com.retekey.core.EditorDeletes.executeRichDelete;
import static com.retekey.core.EditorDeletes.executeTerminalErase;
import static com.retekey.core.ExecutionResults.actionless;
import static com.retekey.core.ExecutionResults.notDispatched;
import static com.retekey.core.ExecutionResults.result;
import static com.retekey.core.ExecutionResults.uncertainOperationFailure;
import static com.retekey.core.RawKeyExecution.executeRawCompatibility;

import java.util.List;

public final class CheckedEditorExecutor {
    public ExecutionResult execute(
        TransitionPlan<?> plan,
        ExecutionContext context,
        EditorEndpointProvider endpointProvider
    ) {
        if (plan == null || context == null || endpointProvider == null) {
            throw new IllegalArgumentException("execution arguments must not be null");
        }

        return executeInternal(plan, context, endpointProvider)
            .withStateBounds(context.bounds());
    }

    private ExecutionResult executeInternal(
        TransitionPlan<?> plan,
        ExecutionContext context,
        EditorEndpointProvider endpointProvider
    ) {
        ExecutionResult preflight = preflight(plan, context);
        if (preflight != null) {
            return preflight;
        }
        if (plan.actions().isEmpty()) {
            return actionless(plan);
        }
        EditorEndpoint endpoint;
        try {
            endpoint = endpointProvider.resolve();
        } catch (RuntimeException ignored) {
            return notDispatched(
                plan,
                ExecutionResult.Reason.CONNECTION_RESOLUTION_RUNTIME_FAILURE
            );
        }
        if (endpoint == null) {
            return notDispatched(plan, ExecutionResult.Reason.NO_CONNECTION);
        }
        if (endpoint.generation() != plan.generation()) {
            return notDispatched(
                plan,
                ExecutionResult.Reason.ENDPOINT_GENERATION_MISMATCH
            );
        }
        if (!endpoint.isCurrent()) {
            return notDispatched(
                plan,
                ExecutionResult.Reason.SESSION_CHANGED_DURING_EXECUTION
            );
        }

        if (endsInAKeyAfterWrites(plan.actions())) {
            // A key pressed while a syllable is still being built: the syllable is written first,
            // then the key goes out. The batched path cannot send a key event, and a plan of both
            // used to throw there — the service caught it, so the syllable landed and the key was
            // lost: 가 then Enter in Termux wrote 가 and ran nothing (interaction matrix, 0.1.175).
            List<KeyAction> actions = plan.actions();
            ExecutionResult written = executeInternal(
                subPlan(plan, actions.subList(0, actions.size() - 1)), context, endpointProvider);
            if (written.isFailure()) {
                return result(
                    plan,
                    written.outcome(),
                    written.reason(),
                    written.cleanupReason(),
                    written.stateEffect(),
                    written.failedActionIndex(),
                    written.failedOperationIndex(),
                    written.cleanupOperationIndex(),
                    written.operationCount(),
                    written.failedActionKind(),
                    written.dispatchedMutationCount(),
                    written.remoteMutationMayHaveOccurred()
                );
            }
            ExecutionResult key = executeRawCompatibility(
                subPlan(plan, actions.subList(actions.size() - 1, actions.size())),
                endpoint,
                context.capabilities());
            boolean wrote = written.dispatchedMutationCount() > 0
                || written.remoteMutationMayHaveOccurred();
            if (!key.isFailure()) {
                return result(
                    plan,
                    ExecutionResult.Outcome.DISPATCHED,
                    ExecutionResult.Reason.NONE,
                    ExecutionResult.Reason.NONE,
                    key.stateEffect(),
                    -1,
                    -1,
                    -1,
                    written.operationCount() + key.operationCount(),
                    null,
                    written.dispatchedMutationCount() + key.dispatchedMutationCount(),
                    false
                );
            }
            if (!wrote) {
                int offset = written.operationCount();
                return result(
                    plan,
                    key.outcome(),
                    key.reason(),
                    key.cleanupReason(),
                    key.stateEffect(),
                    actions.size() - 1,
                    key.failedOperationIndex() < 0 ? -1 : offset + key.failedOperationIndex(),
                    key.cleanupOperationIndex() < 0 ? -1 : offset + key.cleanupOperationIndex(),
                    offset + key.operationCount(),
                    actions.get(actions.size() - 1).kind(),
                    key.dispatchedMutationCount(),
                    key.remoteMutationMayHaveOccurred()
                );
            }
            // The text is in the editor and the key is not. Reporting only the key's failure
            // would read as "nothing happened" and keep the syllable composing that already
            // landed (review R01): the whole plan is uncertain, with the write counted.
            int offset = written.operationCount();
            return result(
                plan,
                ExecutionResult.Outcome.UNCERTAIN,
                key.reason(),
                key.cleanupReason(),
                ExecutionResult.StateEffect.RESET_DESYNCHRONIZED,
                actions.size() - 1,
                offset + Math.max(0, key.failedOperationIndex()),
                key.cleanupOperationIndex() < 0 ? -1 : offset + key.cleanupOperationIndex(),
                offset + key.operationCount(),
                actions.get(actions.size() - 1).kind(),
                written.dispatchedMutationCount() + key.dispatchedMutationCount(),
                true
            );
        }

        boolean rawEditor = context.capabilities().deletionMode()
            == EditorCapabilities.DeletionMode.RAW_KEY;
        // A raw-key editor (a terminal like Termius reporting TYPE_NULL) uses key events for
        // deletion and enter, but plain committed text still goes through the ordinary commit path
        // so typed characters actually land.
        // A raw Enter (KEYCODE_ENTER) and raw keys go out as key events on ANY editor — that is how
        // Enter reaches a terminal, and how a normal field sees a real Enter press.
        // The single-action raw path handles exactly one action; a plan of several — the shape
        // materialised composition takes — goes through the ordinary path, which walks them in
        // order and, for an editor with no buffer, deletes by key event anyway.
        if (isSingleRawKey(plan.actions())
            || isSingleRawEnter(plan.actions())
            || (rawEditor && plan.actions().size() == 1
                && (plan.actions().get(0).kind() == KeyAction.Kind.DELETE_BACKWARD
                    || plan.actions().get(0).kind() == KeyAction.Kind.PERFORM_EDITOR_ACTION))) {
            return executeRawCompatibility(plan, endpoint, context.capabilities());
        }
        return executeRichPlan(plan, context, endpoint);
    }

    private static ExecutionResult preflight(TransitionPlan<?> plan, ExecutionContext context) {
        if (!context.isAccepting()) {
            return notDispatched(plan, ExecutionResult.Reason.SESSION_STOPPED);
        }
        if (plan.generation() != context.generation()) {
            return notDispatched(plan, ExecutionResult.Reason.STALE_GENERATION);
        }
        if (plan.baseRevision() != context.revision()) {
            return notDispatched(plan, ExecutionResult.Reason.STALE_REVISION);
        }
        if (!context.capabilities().isSupported()) {
            return notDispatched(plan, ExecutionResult.Reason.UNSUPPORTED_EDITOR);
        }
        // Deletion is never refused for an unknown selection: deleteSurroundingTextInCodePoints
        // deletes relative to the editor's own cursor, so it works whether or not the IME knows
        // the position. Refusing it here is what made backspace stop working in terminals once
        // they reported an unknown selection.
        // Composing is not what makes a field private. A sensitive field is one this keyboard
        // must not *read* and must not remember — both still hold below — but refusing to compose
        // in one means Korean cannot be typed there at all, and a terminal reports the
        // visible-password variation precisely because it wants no suggestions (issue #7).
        if (context.capabilities().deletionMode()
            == EditorCapabilities.DeletionMode.RAW_KEY
            && !plan.actions().isEmpty()
            && !isTerminalWritable(plan.actions())) {
            return notDispatched(plan, ExecutionResult.Reason.UNSUPPORTED_EDITOR);
        }
        return null;
    }

    /**
     * Whether every action in this plan is one an editor with no composing region can take:
     * committed text, a delete, a key. Composition arrives already rewritten into these
     * (HangulInputProcessor's by-commits path), and it arrives as a plan of several actions —
     * take back what was materialised, then commit what replaces it — so the old rule of "one
     * action, and only these kinds" refused every Korean syllable in a terminal (issue #7).
     */
    private static boolean isTerminalWritable(List<KeyAction> actions) {
        if (actions.isEmpty()) {
            return false;
        }
        for (KeyAction action : actions) {
            switch (action.kind()) {
                case COMMIT_TEXT:
                case DELETE_BACKWARD:
                case DELETE_RECENT:
                case RECOMPOSE_PREVIOUS:
                case RAW_ENTER:
                case RAW_KEY:
                case PERFORM_EDITOR_ACTION:
                    break;
                default:
                    return false;
            }
        }
        return true;
    }

    /** Writes of text followed by one key event — the shape a flush before a key takes. */
    private static boolean endsInAKeyAfterWrites(List<KeyAction> actions) {
        if (actions.size() < 2) {
            return false;
        }
        KeyAction.Kind last = actions.get(actions.size() - 1).kind();
        if (last != KeyAction.Kind.RAW_KEY && last != KeyAction.Kind.RAW_ENTER) {
            return false;
        }
        for (int i = 0; i < actions.size() - 1; i++) {
            switch (actions.get(i).kind()) {
                case RAW_KEY:
                case RAW_ENTER:
                case PERFORM_EDITOR_ACTION:
                    return false;
                default:
                    break;
            }
        }
        return true;
    }

    private static <S> TransitionPlan<S> subPlan(TransitionPlan<S> plan, List<KeyAction> actions) {
        return TransitionPlan.of(plan.generation(), plan.baseRevision(), plan.disposition(),
            plan.proposedState(), plan.expectedBounds(), new java.util.ArrayList<>(actions));
    }

    private static boolean isSingleRawKey(List<KeyAction> actions) {
        return actions.size() == 1 && actions.get(0).kind() == KeyAction.Kind.RAW_KEY;
    }

    private static boolean isSingleRawEnter(List<KeyAction> actions) {
        return actions.size() == 1 && actions.get(0).kind() == KeyAction.Kind.RAW_ENTER;
    }

    private static ExecutionResult executeRichPlan(
        TransitionPlan<?> plan,
        ExecutionContext context,
        EditorEndpoint endpoint
    ) {
        List<KeyAction> actions = plan.actions();
        KeyAction last = actions.get(actions.size() - 1);
        boolean hasFocusAction = last.kind() == KeyAction.Kind.PERFORM_EDITOR_ACTION;
        int batchedActionCount = hasFocusAction ? actions.size() - 1 : actions.size();

        ExecutionResult prefixResult = null;
        if (batchedActionCount > 0) {
            prefixResult = executeBatched(plan, context, endpoint, batchedActionCount);
            if (prefixResult.isFailure()) {
                return prefixResult;
            }
        }
        if (!hasFocusAction) {
            return prefixResult;
        }
        return executeFocusAction(
            plan,
            endpoint,
            last,
            prefixResult == null ? 0 : prefixResult.dispatchedMutationCount(),
            prefixResult == null ? 0 : prefixResult.operationCount()
        );
    }

    static ExecutionResult executeFocusAction(
        TransitionPlan<?> plan,
        EditorEndpoint endpoint,
        KeyAction action,
        int previouslyDispatched,
        int previousOperationCount
    ) {
        EditorCallResult call = guardedCall(
            endpoint,
            () -> endpoint.bridge().performEditorAction(action.actionId())
        );
        if (!call.isSucceeded()) {
            if (call.isStaleSession()) {
                if (previouslyDispatched == 0) {
                    return notDispatched(
                        plan, ExecutionResult.Reason.SESSION_CHANGED_DURING_EXECUTION);
                }
                return result(
                    plan,
                    ExecutionResult.Outcome.UNCERTAIN,
                    ExecutionResult.Reason.SESSION_CHANGED_DURING_EXECUTION,
                    ExecutionResult.Reason.NONE,
                    ExecutionResult.StateEffect.RESET_DESYNCHRONIZED,
                    plan.actions().size() - 1,
                    previousOperationCount,
                    -1,
                    previousOperationCount,
                    action.kind(),
                    previouslyDispatched,
                    true
                );
            }
            return uncertainOperationFailure(
                plan,
                call,
                plan.actions().size() - 1,
                previousOperationCount,
                action.kind(),
                previouslyDispatched,
                previousOperationCount + 1
            );
        }
        return result(
            plan,
            ExecutionResult.Outcome.DISPATCHED,
            ExecutionResult.Reason.NONE,
            ExecutionResult.Reason.NONE,
            ExecutionResult.StateEffect.ADOPT_PROPOSED_AWAITING_CONFIRMATION,
            -1,
            -1,
            -1,
            previousOperationCount + 1,
            null,
            previouslyDispatched + 1,
            false
        );
    }

    private static ExecutionResult executeBatched(
        TransitionPlan<?> plan,
        ExecutionContext context,
        EditorEndpoint endpoint,
        int actionCount
    ) {
        EditorBridge bridge = endpoint.bridge();
        List<KeyAction> actions = plan.actions();
        ExecutionResult.Reason primaryReason = ExecutionResult.Reason.NONE;
        ExecutionResult.Reason cleanupReason = ExecutionResult.Reason.NONE;
        int failedActionIndex = -1;
        int failedOperationIndex = -1;
        int cleanupOperationIndex = -1;
        KeyAction.Kind failedActionKind = null;
        int dispatched = 0;
        int operationIndex = 0;
        boolean confirmedNoEffect = false;
        boolean remoteMutationMayHaveOccurred = false;
        EditorBounds actionBounds = context.bounds();

        EditorCallResult begin = guardedCall(endpoint, bridge::beginBatchEdit);
        if (begin.isStaleSession()) {
            return notDispatched(
                plan,
                ExecutionResult.Reason.SESSION_CHANGED_DURING_EXECUTION
            );
        }
        operationIndex++;
        if (!begin.isSucceeded()) {
            primaryReason = begin.isRejected()
                ? ExecutionResult.Reason.BATCH_BEGIN_FALSE
                : ExecutionResult.Reason.BATCH_BEGIN_RUNTIME_FAILURE;
            failedOperationIndex = operationIndex - 1;
        }

        try {
            if (primaryReason == ExecutionResult.Reason.NONE) {
                for (int index = 0; index < actionCount; index++) {
                    KeyAction action = actions.get(index);
                    int actionStartOperation = operationIndex;
                    ActionExecution actionResult = executeAction(
                        endpoint,
                        action,
                        actionBounds,
                        context.capabilities()
                    );
                    operationIndex += actionResult.operationCount;
                    dispatched += actionResult.dispatchedMutationCount;
                    confirmedNoEffect |= actionResult.confirmedNoEffect;
                    if (!actionResult.succeeded) {
                        primaryReason = actionResult.reason;
                        failedActionIndex = index;
                        failedOperationIndex = actionStartOperation
                            + actionResult.failedOperationOffset;
                        failedActionKind = action.kind();
                        if (actionResult.cleanupReason != ExecutionResult.Reason.NONE) {
                            cleanupReason = actionResult.cleanupReason;
                            cleanupOperationIndex = actionStartOperation
                                + actionResult.cleanupOperationOffset;
                        }
                        remoteMutationMayHaveOccurred = actionResult.remoteMutationMayHaveOccurred
                            || dispatched > 0;
                        break;
                    }
                    actionBounds = EditorBoundsPredictor.after(actionBounds, action);
                }
            }
        } finally {
            EditorCallResult end = safeCall(bridge::endBatchEdit);
            operationIndex++;
            if (!end.isSucceeded()) {
                if (cleanupReason == ExecutionResult.Reason.NONE) {
                    cleanupReason = end.isRejected()
                        ? ExecutionResult.Reason.BATCH_END_FALSE
                        : ExecutionResult.Reason.BATCH_END_RUNTIME_FAILURE;
                    cleanupOperationIndex = operationIndex - 1;
                }
                if (primaryReason == ExecutionResult.Reason.NONE) {
                    failedOperationIndex = cleanupOperationIndex;
                }
            }
        }

        if (primaryReason == ExecutionResult.Reason.NONE
            && cleanupReason == ExecutionResult.Reason.NONE) {
            return result(
                plan,
                dispatched == 0 && confirmedNoEffect
                    ? ExecutionResult.Outcome.CONFIRMED_NO_EFFECT
                    : ExecutionResult.Outcome.DISPATCHED,
                ExecutionResult.Reason.NONE,
                ExecutionResult.Reason.NONE,
                dispatched == 0 && confirmedNoEffect
                    ? ExecutionResult.StateEffect.ADOPT_PROPOSED_SYNCED
                    : ExecutionResult.StateEffect.ADOPT_PROPOSED_AWAITING_CONFIRMATION,
                -1,
                -1,
                -1,
                operationIndex,
                null,
                dispatched,
                false
            );
        }

        ExecutionResult.Reason resultReason = primaryReason == ExecutionResult.Reason.NONE
            ? cleanupReason
            : primaryReason;
        remoteMutationMayHaveOccurred |= dispatched > 0;
        remoteMutationMayHaveOccurred |= primaryReason
            == ExecutionResult.Reason.BATCH_BEGIN_RUNTIME_FAILURE;
        remoteMutationMayHaveOccurred |= cleanupReason != ExecutionResult.Reason.NONE
            && begin.isSucceeded();
        return result(
            plan,
            remoteMutationMayHaveOccurred
                ? ExecutionResult.Outcome.UNCERTAIN
                : ExecutionResult.Outcome.NOT_DISPATCHED,
            resultReason,
            cleanupReason,
            remoteMutationMayHaveOccurred
                ? ExecutionResult.StateEffect.RESET_DESYNCHRONIZED
                : ExecutionResult.StateEffect.KEEP_CURRENT,
            failedActionIndex,
            failedOperationIndex,
            cleanupOperationIndex,
            operationIndex,
            failedActionKind,
            dispatched,
            remoteMutationMayHaveOccurred
        );
    }

    private static ActionExecution executeAction(
        EditorEndpoint endpoint,
        KeyAction action,
        EditorBounds bounds,
        EditorCapabilities capabilities
    ) {
        EditorBridge bridge = endpoint.bridge();
        switch (action.kind()) {
            case COMMIT_TEXT:
                return mutationCall(guardedCall(
                    endpoint,
                    () -> bridge.commitText(action.text(), 1)
                ));
            case SET_COMPOSING_TEXT:
                return mutationCall(guardedCall(
                    endpoint,
                    () -> bridge.setComposingText(action.text(), 1)
                ));
            case FINISH_COMPOSING:
                return mutationCall(guardedCall(endpoint, bridge::finishComposingText));
            case DELETE_BACKWARD:
                return executeRichDelete(endpoint, bounds, capabilities);
            case RECOMPOSE_PREVIOUS:
                return executeRecompose(endpoint, action, bounds);
            case DELETE_RECENT: {
                // Our own just-committed characters: the surrounding-text call is reliable here
                // on every editor, remote-desktop dummies included, and cannot be key-filtered —
                // except a terminal, where nothing behind the connection holds text for it to
                // act on, so the take-back is the terminal's own erase character, sent as text.
                int count = action.recentCount();
                if (!capabilities.hasSurroundingText()) {
                    return executeTerminalErase(endpoint, count);
                }
                EditorCallResult recent = guardedCall(
                    endpoint,
                    () -> bridge.deleteSurroundingTextInCodePoints(count, 0)
                );
                int calls = 1;
                if (recent.isRejected()) {
                    // Below API 24 the code-point call does not exist and is always refused (the
                    // legacy build). What is taken back is our own Hangul, one UTF-16 unit each,
                    // the same fallback a recompose takes.
                    recent = guardedCall(endpoint, () -> bridge.deleteSurroundingText(count, 0));
                    calls++;
                }
                return recent.isSucceeded()
                    ? ActionExecution.dispatched(1, calls)
                    : ActionExecution.failure(reasonForOperation(recent), calls,
                        !recent.isStaleSession());
            }
            case PERFORM_EDITOR_ACTION:
            case RAW_ENTER:
            case RAW_KEY:
                throw new IllegalStateException("terminal action reached batched executor");
            default:
                throw new IllegalStateException("unsupported editor action kind");
        }
    }
}
