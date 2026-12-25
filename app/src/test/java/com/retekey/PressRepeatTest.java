package com.retekey;

import java.util.ArrayList;
import java.util.List;
import org.junit.Assert;
import org.junit.Test;

/** RFC-0018 H1: a repeat that is stopped while it is running must not book itself again. */
public final class PressRepeatTest {
    private static final class Clock implements PressRepeat.Scheduler {
        final List<Runnable> booked = new ArrayList<>();

        @Override
        public void post(Runnable task, long delayMs) {
            booked.add(task);
        }

        @Override
        public void cancel(Runnable task) {
            while (booked.remove(task)) {
                // Every booking of it.
            }
        }

        void tick() {
            booked.remove(0).run();
        }
    }

    @Test
    public void repeatsUntilStopped() {
        Clock clock = new Clock();
        int[] typed = new int[1];
        PressRepeat repeat = new PressRepeat(clock, () -> typed[0]++);
        repeat.start(300, 50);
        clock.tick();
        clock.tick();
        Assert.assertEquals(2, typed[0]);
        repeat.stop();
        Assert.assertTrue(clock.booked.isEmpty());
    }

    @Test
    public void stoppedByItsOwnActionStaysStopped() {
        Clock clock = new Clock();
        PressRepeat[] box = new PressRepeat[1];
        box[0] = new PressRepeat(clock, () -> box[0].stop());
        box[0].start(300, 50);
        clock.tick();
        Assert.assertTrue("the dead view's key kept typing", clock.booked.isEmpty());
    }

    @Test
    public void restartedByItsOwnActionIsBookedOnce() {
        Clock clock = new Clock();
        PressRepeat[] box = new PressRepeat[1];
        box[0] = new PressRepeat(clock, () -> {
            box[0].stop();
            box[0].start(300, 50);
        });
        box[0].start(300, 50);
        clock.tick();
        Assert.assertEquals(1, clock.booked.size());
    }
}
