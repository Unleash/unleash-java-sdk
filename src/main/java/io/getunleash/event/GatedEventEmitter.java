package io.getunleash.event;

import io.getunleash.UnleashException;
import java.util.concurrent.atomic.AtomicBoolean;

public final class GatedEventEmitter {
    private final AtomicBoolean ready = new AtomicBoolean(false);
    private final EventDispatcher eventDispatcher;
    private final ReadyCountdown readyCountdown;

    public GatedEventEmitter(EventDispatcher eventDispatcher) {
        this(eventDispatcher, new ReadyCountdown(1));
    }

    public GatedEventEmitter(EventDispatcher eventDispatcher, ReadyCountdown readyCountdown) {
        this.eventDispatcher = eventDispatcher;
        this.readyCountdown = readyCountdown;
    }

    public void ready() {
        if (ready.compareAndSet(false, true) && readyCountdown.arrive()) {
            eventDispatcher.dispatch(new UnleashReady());
        }
    }

    public void update(ClientFeaturesResponse clientFeaturesResponse) {
        eventDispatcher.dispatch(clientFeaturesResponse);
    }

    public void error(UnleashException exception) {
        eventDispatcher.dispatch(exception);
    }
}
