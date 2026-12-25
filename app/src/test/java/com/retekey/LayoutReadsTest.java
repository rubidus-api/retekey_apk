package com.retekey;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Assert;
import org.junit.Test;

/** RFC-0018 M5: reading somebody else's file, a bounded number at a time, and letting go of it. */
public final class LayoutReadsTest {
    @Test
    public void readsAndDelivers() throws Exception {
        CountDownLatch done = new CountDownLatch(1);
        AtomicReference<LayoutStreamReader.Result> got = new AtomicReference<>();
        new LayoutReads(1).start(() -> new ByteArrayInputStream(new byte[] {'a'}), 10, Runnable::run,
            result -> {
                got.set(result);
                done.countDown();
            });
        Assert.assertTrue(done.await(5, TimeUnit.SECONDS));
        Assert.assertEquals("a", got.get().text);
    }

    @Test
    public void providersThatNeverAnswerCannotPileUpThreads() {
        CountDownLatch never = new CountDownLatch(1);
        LayoutReads reads = new LayoutReads(2);
        List<LayoutStreamReader.Result> answers = new ArrayList<>();
        try {
            for (int i = 0; i < 2; i++) {
                reads.start(() -> blocked(never), 10, Runnable::run, answers::add);
            }
            Assert.assertTrue(answers.isEmpty());
            reads.start(() -> blocked(never), 10, Runnable::run, answers::add);
            Assert.assertEquals("the third is refused at once", 1, answers.size());
            Assert.assertEquals(LayoutStreamReader.Status.UNREADABLE, answers.get(0).status);
        } finally {
            never.countDown();
        }
    }

    @Test
    public void aCancelledReadClosesTheStreamAndTellsNobody() throws Exception {
        CountDownLatch opened = new CountDownLatch(1);
        CountDownLatch closed = new CountDownLatch(1);
        AtomicBoolean told = new AtomicBoolean();
        LayoutReads reads = new LayoutReads(1);
        LayoutReads.Request request = reads.start(() -> new InputStream() {
            @Override
            public int read() throws java.io.IOException {
                opened.countDown();
                try {
                    closed.await(5, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                throw new java.io.IOException("closed");
            }

            @Override
            public void close() {
                closed.countDown();
            }
        }, 10, Runnable::run, result -> told.set(true));
        Assert.assertTrue(opened.await(5, TimeUnit.SECONDS));
        request.cancel();
        Assert.assertTrue(closed.await(1, TimeUnit.SECONDS));
        Thread.sleep(100);
        Assert.assertFalse(told.get());
    }

    private static InputStream blocked(CountDownLatch never) {
        try {
            never.await(20, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        return new ByteArrayInputStream(new byte[0]);
    }
}
