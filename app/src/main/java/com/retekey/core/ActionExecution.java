package com.retekey.core;

/** How one action of a plan went: what was sent, and what is known about its effect. */
final class ActionExecution {
    final boolean succeeded;
    final boolean confirmedNoEffect;
    final ExecutionResult.Reason reason;
    final int operationCount;
    final int dispatchedMutationCount;
    final boolean remoteMutationMayHaveOccurred;
    final int failedOperationOffset;
    final ExecutionResult.Reason cleanupReason;
    final int cleanupOperationOffset;

    private ActionExecution(
        boolean succeeded,
        boolean confirmedNoEffect,
        ExecutionResult.Reason reason,
        int operationCount,
        int dispatchedMutationCount,
        boolean remoteMutationMayHaveOccurred,
        int failedOperationOffset,
        ExecutionResult.Reason cleanupReason,
        int cleanupOperationOffset
    ) {
        this.succeeded = succeeded;
        this.confirmedNoEffect = confirmedNoEffect;
        this.reason = reason;
        this.operationCount = operationCount;
        this.dispatchedMutationCount = dispatchedMutationCount;
        this.remoteMutationMayHaveOccurred = remoteMutationMayHaveOccurred;
        this.failedOperationOffset = failedOperationOffset;
        this.cleanupReason = cleanupReason;
        this.cleanupOperationOffset = cleanupOperationOffset;
    }

    static ActionExecution dispatched(int mutations, int operations) {
        return new ActionExecution(
            true,
            false,
            ExecutionResult.Reason.NONE,
            operations,
            mutations,
            false,
            -1,
            ExecutionResult.Reason.NONE,
            -1
        );
    }

    static ActionExecution noEffect(int operations) {
        return new ActionExecution(
            true,
            true,
            ExecutionResult.Reason.NONE,
            operations,
            0,
            false,
            -1,
            ExecutionResult.Reason.NONE,
            -1
        );
    }

    static ActionExecution failure(
        ExecutionResult.Reason reason,
        int operations,
        boolean remoteMutationMayHaveOccurred
    ) {
        return failure(reason, operations, remoteMutationMayHaveOccurred, 0);
    }

    static ActionExecution failure(
        ExecutionResult.Reason reason,
        int operations,
        boolean remoteMutationMayHaveOccurred,
        int dispatchedMutationCount
    ) {
        return failureWithOffsets(
            reason,
            operations,
            remoteMutationMayHaveOccurred,
            dispatchedMutationCount,
            Math.max(0, operations - 1),
            ExecutionResult.Reason.NONE,
            -1
        );
    }

    static ActionExecution failureWithOffsets(
        ExecutionResult.Reason reason,
        int operations,
        boolean remoteMutationMayHaveOccurred,
        int dispatchedMutationCount,
        int failedOperationOffset,
        ExecutionResult.Reason cleanupReason,
        int cleanupOperationOffset
    ) {
        return new ActionExecution(
            false,
            false,
            reason,
            operations,
            dispatchedMutationCount,
            remoteMutationMayHaveOccurred,
            failedOperationOffset,
            cleanupReason,
            cleanupOperationOffset
        );
    }
}
