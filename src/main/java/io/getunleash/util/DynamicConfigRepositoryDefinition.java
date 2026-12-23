package io.getunleash.util;

import io.getunleash.engine.UnleashEngine;
import io.getunleash.event.GatedEventEmitter;
import io.getunleash.event.UnleashSubscriber;
import io.getunleash.lang.Nullable;
import io.getunleash.repository.BackupHandler;
import io.getunleash.repository.FetchTarget;
import io.getunleash.repository.FetchWorker;
import io.getunleash.repository.PollingFeatureFetcher;
import io.getunleash.repository.RepositoryDefinition;
import io.getunleash.repository.ToggleBootstrapProvider;

final class DynamicConfigRepositoryDefinition implements RepositoryDefinition {
    private final DynamicConfigOptions options;
    private final UnleashURLs urls;
    private final String backupFile;
    private final UnleashSubscriber subscriber;

    DynamicConfigRepositoryDefinition(
            DynamicConfigOptions options,
            UnleashURLs urls,
            String toggleBackupFile,
            UnleashSubscriber subscriber) {
        this.options = options;
        this.urls = urls;
        this.backupFile =
                options.getBackupFile() != null
                        ? options.getBackupFile()
                        : toggleBackupFile.replaceFirst("(\\.json)?$", "-dynamic-configs.json");
        this.subscriber = new DynamicConfigSubscriber(subscriber);
    }

    @Override
    public FetchTarget getFetchTarget() {
        return new FetchTarget(urls.getFetchDynamicConfigsURL(), options.getFetchInterval());
    }

    @Override
    public FetchWorker createFetchWorker(
            UnleashConfig config,
            UnleashEngine engine,
            BackupHandler backupHandler,
            GatedEventEmitter eventEmitter) {
        FetchTarget target = getFetchTarget();
        return new PollingFeatureFetcher(
                config,
                target,
                options.getFetcherFactory().apply(config, target),
                engine,
                backupHandler,
                eventEmitter);
    }

    @Override
    public String getBackupFile() {
        return backupFile;
    }

    @Override
    @Nullable
    public ToggleBootstrapProvider getBootstrapProvider() {
        return options.getBootstrapProvider();
    }

    @Override
    public UnleashSubscriber getSubscriber() {
        return subscriber;
    }
}
