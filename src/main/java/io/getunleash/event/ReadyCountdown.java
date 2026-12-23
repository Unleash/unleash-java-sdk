package io.getunleash.event;

import java.util.concurrent.atomic.AtomicInteger;

public final class ReadyCountdown {
    private final AtomicInteger remaining;

    public ReadyCountdown(int repositories) {
        this.remaining = new AtomicInteger(repositories);
    }

    boolean arrive() {
        return remaining.decrementAndGet() == 0;
    }
}
