package com.odyssey.fitnessapp.nutrition;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.function.LongSupplier;

/**
 * At most {@code maxPerMinute} calls in any sliding minute. Open Food Facts is a free service
 * that blocks clients exceeding its limits; this keeps the whole server well under them.
 */
final class RequestBudget {

    private static final long MINUTE_NANOS = 60_000_000_000L;

    private final int maxPerMinute;
    private final LongSupplier nanoTime;
    private final Deque<Long> recent = new ArrayDeque<>();

    RequestBudget(int maxPerMinute, LongSupplier nanoTime) {
        if (maxPerMinute <= 0) throw new IllegalArgumentException("maxPerMinute must be positive");
        this.maxPerMinute = maxPerMinute;
        this.nanoTime = nanoTime;
    }

    synchronized boolean tryAcquire() {
        long now = nanoTime.getAsLong();
        while (!recent.isEmpty() && now - recent.peekFirst() >= MINUTE_NANOS) {
            recent.pollFirst();
        }
        if (recent.size() >= maxPerMinute) return false;
        recent.addLast(now);
        return true;
    }
}
