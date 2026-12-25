package com.retekey.core;

import static com.retekey.core.CheckedEditorExecutor.executeFocusAction;
import static com.retekey.core.EditorCalls.guardedCall;
import static com.retekey.core.EditorCalls.reasonForOperation;
import static com.retekey.core.EditorCalls.safeCall;
import static com.retekey.core.ExecutionResults.notDispatched;
import static com.retekey.core.ExecutionResults.result;

import java.util.List;

/** Sends a key as the key events a terminal or a remote desktop reads. */
final class RawKeyExecution {
    private RawKeyExecution() {
    }

    /**
     * 이 코드를 감쌀 **진짜 수식키**들 — 원격데스크톱 프로파일에서만, 그리고 코드가 있을 때만.
     * 순서는 고정이다(Ctrl → Shift → Alt → Meta): 같은 코드가 언제나 같은 열로 나가야
     * 저쪽에서 재현된다.
     */
    private static java.util.List<RawKey> modifierFrame(
        EditorCapabilities capabilities,
        java.util.Set<KeyModifier> modifiers,
        boolean physical
    ) {
        if (capabilities == null || modifiers.isEmpty()) {
            return java.util.Collections.emptyList();
        }
        java.util.List<RawKey> frame = new java.util.ArrayList<>(4);
        if (!physical && !capabilities.deleteByKeyEvents()) {
            // An ordinary text field needs Shift's own press before the arrow: it decides whether
            // an arrow selects from the Shift key having been pressed (MetaKeyKeyListener), not
            // from the meta state carried on the arrow, so without this the bar's Shift+arrow only
            // moved the cursor (§15.39). The other modifiers stay as they were: the field turns
            // them into its own shortcuts from the meta state alone.
            if (modifiers.contains(KeyModifier.SHIFT)) {
                frame.add(RawKey.SHIFT_LEFT);
            }
            return frame;
        }
        if (modifiers.contains(KeyModifier.CTRL)) {
            frame.add(RawKey.CTRL_LEFT);
        }
        if (modifiers.contains(KeyModifier.SHIFT)) {
            frame.add(RawKey.SHIFT_LEFT);
        }
        if (modifiers.contains(KeyModifier.ALT)) {
            frame.add(RawKey.ALT_LEFT);
        }
        if (modifiers.contains(KeyModifier.META)) {
            frame.add(RawKey.META_LEFT);
        }
        return frame;
    }

    private static KeyModifier modifierOf(RawKey key) {
        switch (key) {
            case CTRL_LEFT: return KeyModifier.CTRL;
            case SHIFT_LEFT: return KeyModifier.SHIFT;
            case ALT_LEFT: return KeyModifier.ALT;
            default: return KeyModifier.META;
        }
    }

    static ExecutionResult executeRawCompatibility(
        TransitionPlan<?> plan,
        EditorEndpoint endpoint,
        EditorCapabilities capabilities
    ) {
        EditorBridge bridge = endpoint.bridge();
        KeyAction action = plan.actions().get(0);
        if (action.kind() == KeyAction.Kind.PERFORM_EDITOR_ACTION) {
            return executeFocusAction(plan, endpoint, action, 0, 0);
        }
        RawKey rawKey;
        java.util.Set<KeyModifier> modifiers;
        if (action.kind() == KeyAction.Kind.RAW_KEY) {
            rawKey = action.rawKey();
            modifiers = action.modifiers();
        } else {
            rawKey = action.kind() == KeyAction.Kind.RAW_ENTER
                ? RawKey.ENTER
                : RawKey.BACKSPACE;
            modifiers = java.util.Collections.emptySet();
        }
        RawKeyPhase phase = action.kind() == KeyAction.Kind.RAW_KEY
            ? action.rawKeyPhase()
            : RawKeyPhase.TAP;
        if (phase != RawKeyPhase.TAP) {
            return executeRawKeyHalf(
                plan, endpoint, capabilities, action, rawKey, modifiers, phase);
        }
        boolean physical = action.kind() == KeyAction.Kind.RAW_KEY && action.isPhysical();
        // ★★★ **원격데스크톱에서는 수식키를 진짜로 누른다** (2026-08-29, 사용자 보고).
        //   릴레이 뒤에는 텍스트 뷰가 없고 저쪽은 **진짜 OS** 다: 릴레이는 KeyEvent 를 저쪽
        //   키 입력으로 옮기면서 **metaState 를 안 본다**. 그래서 Ctrl+C 가 `c` 로 도착했고,
        //   액션바의 잘라내기·복사와 터치 자판의 Ctrl+X/C/V/A 가 **원격에서만** 죽어 있었다.
        //   ⇒ 그 프로파일에서만 코드를 프레임으로 감싼다: Ctrl down → C down/up → Ctrl up.
        //   ☞ 로컬 편집기는 **그대로** 둔다 — 거기서는 metaState 하나면 TextView 가 읽고,
        //     수식키를 따로 보내면 다른 앱의 단축키까지 깨울 수 있다.
        java.util.List<RawKey> frame = modifierFrame(capabilities, modifiers, physical);
        // ★★ 프레임이 있으면 본 키는 **맨 키**로 보낸다 (2026-08-29, 사용자 계측).
        //   원격 키 테스터가 보여준 것: 우리 Ctrl 은 저쪽에 도착하는데 **글자가 안 온다**.
        //   meta 를 실은 글자의 유니코드는 제어문자(Ctrl+B=0x02)가 되고, 릴레이는 그런
        //   이벤트를 입력 문자가 아니라며 거른다. 릴레이 자체 Ctrl 기능이 잘 되는 이유가
        //   정확히 이 모양이다 — Ctrl 상태 + 평범한 글자. 저쪽 OS 의 수식 상태는 프레임의
        //   진짜 Ctrl down 이 이미 세워 두었으므로, 글자에 meta 를 겹쳐 실을 이유가 없다.
        // ★★★ v0.1.144 의 "맨 글자" 는 도착은 시켰지만 **조합이 안 됐다** (사용자 실기): 릴레이의
        //   소프트 경로는 이벤트를 하나씩 처리해 Ctrl 따로, a 따로 원격에 넣는다. 물리 키보드의
        //   Ctrl+A 는 되므로, 프레임 있는 코드는 이벤트를 **물리 키보드 모양**(키보드 source,
        //   실제 스캔코드, 소프트 플래그 제거)으로 입혀 릴레이의 하드웨어 경로 — 수식 상태를
        //   추적해 조합하는 경로 — 를 타게 한다. 글자에는 meta 도 도로 싣는다.
        // A key from the remote-desktop page is dressed so with or without a frame: its whole
        // point is to reach the far side as a key, never as a character typed there.
        boolean dressAsHardware = !frame.isEmpty() || physical;
        // The chord owns every modifier it pressed until it has let it go (review R01). A press
        // is attempted only while the session is still this one, and after a refused, throwing
        // or stale press nothing more is pressed: Ctrl+C whose Ctrl failed must not arrive as a
        // bare C. Whatever was pressed is released in the finally below, in reverse, through this
        // endpoint's own bridge — the connection it was pressed on, never whichever editor
        // replaced it. If that connection is already gone the release cannot reach it either;
        // the result then says a modifier may be left down instead of claiming a shortcut.
        java.util.Set<KeyModifier> held = java.util.EnumSet.noneOf(KeyModifier.class);
        java.util.List<RawKey> pressed = new java.util.ArrayList<>(frame.size());
        int operation = 0;
        EditorCallResult prerequisite = null;
        int prerequisiteIndex = -1;
        EditorCallResult down = null;
        EditorCallResult up = null;
        int downIndex = -1;
        int upIndex = -1;
        int staleDownIndex = -1;
        ExecutionResult.Reason releaseReason = ExecutionResult.Reason.NONE;
        int releaseIndex = -1;
        try {
            for (RawKey modifierKey : frame) {
                java.util.Set<KeyModifier> chord = java.util.EnumSet.copyOf(held);
                chord.add(modifierOf(modifierKey));
                if (!endpoint.isCurrent()) {
                    prerequisite = EditorCallResult.staleSession();
                    prerequisiteIndex = operation;
                    break;
                }
                pressed.add(modifierKey);
                held.add(modifierOf(modifierKey));
                prerequisiteIndex = operation++;
                EditorCallResult modifierDown = safeCall(() -> bridge.sendRawKey(
                    RawEditorKey.hardware(modifierKey, chord, RawEditorKey.Action.DOWN)));
                if (!modifierDown.isSucceeded()) {
                    prerequisite = modifierDown;
                    break;
                }
            }
            if (prerequisite == null) {
                boolean hw = dressAsHardware;
                down = guardedCall(endpoint, () -> bridge.sendRawKey(hw
                    ? RawEditorKey.hardware(rawKey, modifiers, RawEditorKey.Action.DOWN)
                    : RawEditorKey.of(rawKey, modifiers, RawEditorKey.Action.DOWN)));
                if (down.isStaleSession()) {
                    staleDownIndex = operation;
                } else {
                    downIndex = operation++;
                    up = safeCall(() -> bridge.sendRawKey(hw
                        ? RawEditorKey.hardware(rawKey, modifiers, RawEditorKey.Action.UP)
                        : RawEditorKey.of(rawKey, modifiers, RawEditorKey.Action.UP)));
                    upIndex = operation++;
                }
            }
        } finally {
            // 누른 역순으로 놓는다 — 실제 손가락이 그렇게 하고, 저쪽 OS 도 그 순서를 기대한다.
            // One release failing does not skip the rest.
            for (int i = pressed.size() - 1; i >= 0; i--) {
                RawKey modifierKey = pressed.get(i);
                held.remove(modifierOf(modifierKey));
                java.util.Set<KeyModifier> stillHeld = java.util.EnumSet.copyOf(held);
                EditorCallResult release = safeCall(() -> bridge.sendRawKey(
                    RawEditorKey.hardware(modifierKey, stillHeld, RawEditorKey.Action.UP)));
                int index = operation++;
                if (!release.isSucceeded() && releaseReason == ExecutionResult.Reason.NONE) {
                    releaseReason = reasonForOperation(release);
                    releaseIndex = index;
                }
            }
        }

        boolean keyNotSent = prerequisite != null || down.isStaleSession();
        if (keyNotSent && pressed.isEmpty()) {
            // Nothing reached the editor, so there is nothing to let go of.
            return notDispatched(
                plan,
                ExecutionResult.Reason.SESSION_CHANGED_DURING_EXECUTION
            );
        }
        if (keyNotSent) {
            // A modifier went down (and was released, as far as this connection allows); the key
            // never went. On a remote desktop a lone Alt or Meta tap is not nothing.
            EditorCallResult failed = prerequisite != null ? prerequisite : down;
            return result(
                plan,
                ExecutionResult.Outcome.UNCERTAIN,
                reasonForOperation(failed),
                releaseReason,
                ExecutionResult.StateEffect.RESET_DESYNCHRONIZED,
                0,
                prerequisite != null ? prerequisiteIndex : staleDownIndex,
                releaseIndex,
                operation,
                action.kind(),
                0,
                true
            );
        }
        if (!down.isSucceeded() || !up.isSucceeded()) {
            EditorCallResult primary = down.isSucceeded() ? up : down;
            boolean bothFailed = !down.isSucceeded() && !up.isSucceeded();
            ExecutionResult.Reason cleanup = releaseReason != ExecutionResult.Reason.NONE
                ? releaseReason
                : (bothFailed ? reasonForOperation(up) : ExecutionResult.Reason.NONE);
            int cleanupOp = releaseReason != ExecutionResult.Reason.NONE
                ? releaseIndex
                : (bothFailed ? upIndex : -1);
            return result(
                plan,
                ExecutionResult.Outcome.UNCERTAIN,
                reasonForOperation(primary),
                cleanup,
                ExecutionResult.StateEffect.RESET_DESYNCHRONIZED,
                0,
                down.isSucceeded() ? upIndex : downIndex,
                cleanupOp,
                operation,
                action.kind(),
                down.isSucceeded() ? 1 : 0,
                true
            );
        }
        if (releaseReason != ExecutionResult.Reason.NONE) {
            // The key landed, but a modifier may still be down on the far side — the batch path's
            // rule for a failed endBatchEdit after good writes.
            return result(
                plan,
                ExecutionResult.Outcome.UNCERTAIN,
                releaseReason,
                releaseReason,
                ExecutionResult.StateEffect.RESET_DESYNCHRONIZED,
                0,
                releaseIndex,
                releaseIndex,
                operation,
                action.kind(),
                1,
                true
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
            operation,
            null,
            1,
            false
        );
    }

    /**
     * Sends one half of a key press — the down that latches a key and leaves it held, or the up
     * that ends it. One editor call, so there is no half-done pair to unwind: it either lands or
     * it does not.
     */
    private static ExecutionResult executeRawKeyHalf(
        TransitionPlan<?> plan,
        EditorEndpoint endpoint,
        EditorCapabilities capabilities,
        KeyAction action,
        RawKey rawKey,
        java.util.Set<KeyModifier> modifiers,
        RawKeyPhase phase
    ) {
        EditorBridge bridge = endpoint.bridge();
        RawEditorKey.Action half = phase == RawKeyPhase.HOLD
            ? RawEditorKey.Action.DOWN
            : RawEditorKey.Action.UP;
        boolean hw = (action.kind() == KeyAction.Kind.RAW_KEY && action.isPhysical())
            || (capabilities != null && capabilities.deleteByKeyEvents());
        EditorCallResult sent = guardedCall(endpoint, () -> bridge.sendRawKey(hw
            ? RawEditorKey.hardware(rawKey, modifiers, half)
            : RawEditorKey.of(rawKey, modifiers, half)));
        if (sent.isStaleSession()) {
            return notDispatched(
                plan,
                ExecutionResult.Reason.SESSION_CHANGED_DURING_EXECUTION
            );
        }
        if (!sent.isSucceeded()) {
            boolean uncertain = sent.kind() == EditorCallResult.Kind.RUNTIME_FAILURE;
            return result(
                plan,
                uncertain
                    ? ExecutionResult.Outcome.UNCERTAIN
                    : ExecutionResult.Outcome.NOT_DISPATCHED,
                reasonForOperation(sent),
                ExecutionResult.Reason.NONE,
                uncertain
                    ? ExecutionResult.StateEffect.RESET_DESYNCHRONIZED
                    : ExecutionResult.StateEffect.KEEP_CURRENT,
                0,
                0,
                -1,
                1,
                action.kind(),
                0,
                uncertain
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
            1,
            null,
            1,
            false
        );
    }
}
