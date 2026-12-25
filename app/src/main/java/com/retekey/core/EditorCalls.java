package com.retekey.core;

/** One guarded call to an editor, which may refuse, throw or have been replaced meanwhile. */
final class EditorCalls {
    private EditorCalls() {
    }

    static ActionExecution mutationCall(EditorCallResult callResult) {
        if (callResult.isSucceeded()) {
            return ActionExecution.dispatched(1, 1);
        }
        return ActionExecution.failure(
            reasonForOperation(callResult),
            1,
            !callResult.isStaleSession()
        );
    }

    static ExecutionResult.Reason reasonForOperation(EditorCallResult callResult) {
        if (callResult.isStaleSession()) {
            return ExecutionResult.Reason.SESSION_CHANGED_DURING_EXECUTION;
        }
        return callResult.isRejected()
            ? ExecutionResult.Reason.OPERATION_FALSE
            : ExecutionResult.Reason.OPERATION_RUNTIME_FAILURE;
    }

    static EditorCallResult safeCall(EditorCall call) {
        try {
            EditorCallResult result = call.invoke();
            return result == null ? EditorCallResult.runtimeFailure() : result;
        } catch (RuntimeException ignored) {
            return EditorCallResult.runtimeFailure();
        }
    }

    static EditorCallResult guardedCall(
        EditorEndpoint endpoint,
        EditorCall call
    ) {
        return endpoint.isCurrent() ? safeCall(call) : EditorCallResult.staleSession();
    }

    private static EditorTextResult safeTextCall(EditorTextCall call) {
        try {
            EditorTextResult result = call.invoke();
            return result == null ? EditorTextResult.runtimeFailure() : result;
        } catch (RuntimeException ignored) {
            return EditorTextResult.runtimeFailure();
        }
    }

    static EditorTextResult guardedTextCall(
        EditorEndpoint endpoint,
        EditorTextCall call
    ) {
        return endpoint.isCurrent() ? safeTextCall(call) : EditorTextResult.staleSession();
    }

    @FunctionalInterface
    interface EditorCall {
        EditorCallResult invoke();
    }

    @FunctionalInterface
    interface EditorTextCall {
        EditorTextResult invoke();
    }
}
