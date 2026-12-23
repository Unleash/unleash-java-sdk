package io.getunleash.repository;

import io.getunleash.engine.UnleashEngine;
import io.getunleash.event.EventDispatcher;
import io.getunleash.event.GatedEventEmitter;
import io.getunleash.event.ReadyCountdown;
import io.getunleash.util.UnleashConfig;

public final class RepositoryFactory {

    private RepositoryFactory() {}

    public static FeatureRepository create(
            UnleashConfig config,
            RepositoryDefinition definition,
            UnleashEngine engine,
            ReadyCountdown readyCountdown) {
        EventDispatcher eventDispatcher =
                new EventDispatcher(definition.getSubscriber(), config.getScheduledExecutor());
        GatedEventEmitter eventEmitter = new GatedEventEmitter(eventDispatcher, readyCountdown);
        BackupHandler backupHandler =
                new FeatureBackupHandlerFile(definition.getBackupFile(), eventDispatcher);
        FetchWorker fetcher =
                definition.createFetchWorker(config, engine, backupHandler, eventEmitter);
        return new FeatureRepositoryImpl(
                config,
                backupHandler,
                engine,
                fetcher,
                definition.getBootstrapProvider(),
                eventDispatcher);
    }
}
