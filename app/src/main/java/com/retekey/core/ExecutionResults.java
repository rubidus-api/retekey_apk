package com.retekey.core;

/** The result of a plan, for each way one can end. */
final class ExecutionResults {
    private ExecutionResults() {
    }

    static ExecutionResult actionless(TransitionPlan<?> plan) {
        return result(
            plan,
            ExecutionResult.Outcome.NO_EDITOR_ACTIONS,
            ExecutionResult.Reason.NONE,
            ExecutionResult.Reason.NONE,
            ExecutionResult.StateEffect.ADOPT_PROPOSED_SYNCED,
            -1,
            -1,
            -1,
            0,
            null,
            0,
            false
        );
    }

    static ExecutionResult uncertainOperationFailure(
        TransitionPlan<?> plan,
        EditorCallResult callResult,
        int failedActionIndex,
        int failedOperationIndex,
        KeyAction.Kind failedActionKind,
        int dispatched,
        int operationCount
    ) {
        return result(
            plan,
            ExecutionResult.Outcome.UNCERTAIN,
            callResult.isRejected()
                ? ExecutionResult.Reason.OPERATION_FALSE
                : ExecutionResult.Reason.OPERATION_RUNTIME_FAILURE,
            ExecutionResult.Reason.NONE,
            ExecutionResult.StateEffect.RESET_DESYNCHRONIZED,
            failedActionIndex,
            failedOperationIndex,
            -1,
            operationCount,
            failedActionKind,
            dispatched,
            true
        );
    }

    static ExecutionResult notDispatched(
        TransitionPlan<?> plan,
        ExecutionResult.Reason reason
    ) {
        return result(
            plan,
            ExecutionResult.Outcome.NOT_DISPATCHED,
            reason,
            ExecutionResult.Reason.NONE,
            ExecutionResult.StateEffect.KEEP_CURRENT,
            -1,
            -1,
            -1,
            0,
            null,
            0,
            false
        );
    }

    static ExecutionResult result(
        TransitionPlan<?> plan,
        ExecutionResult.Outcome outcome,
        ExecutionResult.Reason reason,
        ExecutionResult.Reason cleanupReason,
        ExecutionResult.StateEffect stateEffect,
        int failedActionIndex,
        int failedOperationIndex,
        int cleanupOperationIndex,
        int operationCount,
        KeyAction.Kind failedActionKind,
        int dispatchedMutationCount,
        boolean remoteMutationMayHaveOccurred
    ) {
        return new ExecutionResult(
            outcome,
            reason,
            cleanupReason,
            stateEffect,
            plan,
            failedActionIndex,
            failedOperationIndex,
            cleanupOperationIndex,
            operationCount,
            failedActionKind,
            dispatchedMutationCount,
            remoteMutationMayHaveOccurred
        );
    }
}
