package com.retekey;

import com.retekey.core.Fn;
import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Reads a shared layout file away from the main thread.
 *
 * <p>Another app's provider decides how long opening and reading take, and may never answer. So
 * only so many reads run at once — one past that is refused rather than queued — and whoever asked
 * can let go: the read then holds nothing of theirs (RFC-0018 M5).
 */
final class LayoutReads {
    interface Opener {
        InputStream open() throws IOException;
    }

    /** One read, until its answer is delivered or whoever asked for it is gone. */
    static final class Request {
        private Fn.Consumer<LayoutStreamReader.Result> receiver;
        private InputStream stream;
        private boolean cancelled;

        private Request(Fn.Consumer<LayoutStreamReader.Result> receiver) {
            this.receiver = receiver;
        }

        /** Forgets the receiver, and closes the stream so a read stuck in it can end. */
        void cancel() {
            InputStream open;
            synchronized (this) {
                cancelled = true;
                receiver = null;
                open = stream;
                stream = null;
            }
            close(open);
        }

        private synchronized boolean holds(InputStream opened) {
            if (cancelled) {
                return false;
            }
            stream = opened;
            return true;
        }

        private synchronized void readingIsOver() {
            stream = null;
        }

        private void deliver(LayoutStreamReader.Result result) {
            Fn.Consumer<LayoutStreamReader.Result> to;
            synchronized (this) {
                to = receiver;
                receiver = null;
            }
            if (to != null) {
                to.accept(result);
            }
        }
    }

    private final int most;
    private final AtomicInteger running = new AtomicInteger();

    LayoutReads(int most) {
        this.most = most;
    }

    /** Starts a read; the answer reaches {@code receiver} through {@code delivery}. */
    Request start(Opener opener, int maxBytes, Executor delivery,
            Fn.Consumer<LayoutStreamReader.Result> receiver) {
        Request request = new Request(receiver);
        if (running.incrementAndGet() > most) {
            running.decrementAndGet();
            delivery.execute(() -> request.deliver(LayoutStreamReader.Result.unreadable()));
            return request;
        }
        Thread thread = new Thread(() -> {
            LayoutStreamReader.Result result;
            try {
                result = read(request, opener, maxBytes);
            } finally {
                running.decrementAndGet();
            }
            delivery.execute(() -> request.deliver(result));
        }, "layout-read");
        thread.setDaemon(true);
        try {
            thread.start();
        } catch (OutOfMemoryError noThread) {
            running.decrementAndGet();
            delivery.execute(() -> request.deliver(LayoutStreamReader.Result.unreadable()));
        }
        return request;
    }

    private static LayoutStreamReader.Result read(Request request, Opener opener, int maxBytes) {
        InputStream in = null;
        try {
            in = opener.open();
            if (!request.holds(in)) {
                return LayoutStreamReader.Result.unreadable();
            }
            return LayoutStreamReader.read(in, maxBytes);
        } catch (IOException | RuntimeException unreadable) {
            return LayoutStreamReader.Result.unreadable();
        } finally {
            request.readingIsOver();
            close(in);
        }
    }

    private static void close(InputStream in) {
        if (in == null) {
            return;
        }
        try {
            in.close();
        } catch (IOException | RuntimeException ignored) {
            // Nothing useful to do about a file that will not close.
        }
    }
}
