package com.mirada;

import java.time.Duration;
import java.util.function.Predicate;

/**
 * Waits for work a test started on threads of its own to end (QUAL-07: tests do not sleep). A test
 * waits on the thing itself: here, the threads the code under test started, joined, so the wait
 * ends the moment they do. State the FX thread sets is waited for with {@code
 * FxTestSupport.waitUntil}, which re-checks on each pulse.
 */
public final class Await {

    private Await() {}

    /**
     * Joins every live platform thread {@code which} picks, within {@code timeout} in all, and says
     * whether each ended. Platform threads only: the JVM does not list virtual ones.
     */
    public static boolean threadsEnd(Duration timeout, Predicate<Thread> which) throws InterruptedException {
        long deadline = System.nanoTime() + timeout.toNanos();
        for (Thread thread : Thread.getAllStackTraces().keySet()) {
            if (thread == Thread.currentThread() || !which.test(thread)) continue;
            long left = deadline - System.nanoTime();
            if (left <= 0 || !thread.join(Duration.ofNanos(left))) return false;
        }
        return true;
    }

    /** As {@link #threadsEnd(Duration, Predicate)}, for the threads named {@code name}. */
    public static boolean threadsEnd(Duration timeout, String name) throws InterruptedException {
        return threadsEnd(timeout, thread -> thread.getName().equals(name));
    }
}
