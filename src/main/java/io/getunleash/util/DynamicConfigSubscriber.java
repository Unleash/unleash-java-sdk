package io.getunleash.util;

import io.getunleash.UnleashException;
import io.getunleash.event.UnleashEvent;
import io.getunleash.event.UnleashReady;
import io.getunleash.event.UnleashSubscriber;

final class DynamicConfigSubscriber implements UnleashSubscriber {

    private final UnleashSubscriber delegate;

    DynamicConfigSubscriber(UnleashSubscriber delegate) {
        this.delegate = delegate;
    }

    @Override
    public void on(UnleashEvent unleashEvent) {
        if (unleashEvent instanceof UnleashException || unleashEvent instanceof UnleashReady) {
            delegate.on(unleashEvent);
        }
    }

    @Override
    public void onError(UnleashException unleashException) {
        delegate.onError(unleashException);
    }

    @Override
    public void onReady(UnleashReady unleashReady) {
        delegate.onReady(unleashReady);
    }
}
