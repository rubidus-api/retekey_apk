package com.retekey;

/**
 * A held key's repeat: acts, then books itself again for as long as it is held.
 *
 * <p>The action may stop it — a repeat that closes a panel swaps the whole input view, and the view
 * it came from is told to let go while the action is still running. What books the next turn
 * therefore asks whether it is still wanted; booking it regardless left a dead view's arrow key
 * typing after the finger was gone (RFC-0018 H1).
 */
final class PressRepeat implements Runnable {
    /** Where the turns are booked: the main thread's handler, or a test's clock. */
    interface Scheduler {
        void post(Runnable task, long delayMs);

        void cancel(Runnable task);
    }

    private final Scheduler scheduler;
    private final Runnable action;
    private long intervalMs;
    /** Counts every start and stop, so a turn can tell whether its own start is still the one. */
    private int turn;
    private boolean running;

    PressRepeat(Scheduler scheduler, Runnable action) {
        this.scheduler = scheduler;
        this.action = action;
    }

    void start(long delayMs, long everyMs) {
        stop();
        running = true;
        intervalMs = everyMs;
        scheduler.post(this, delayMs);
    }

    void stop() {
        turn++;
        running = false;
        scheduler.cancel(this);
    }

    @Override
    public void run() {
        if (!running) {
            return;
        }
        int mine = turn;
        action.run();
        if (running && turn == mine) {
            scheduler.post(this, intervalMs);
        }
    }
}
