package io.getunleash.util;

import io.getunleash.engine.UnleashEngine;
import io.getunleash.event.GatedEventEmitter;
import io.getunleash.event.UnleashSubscriber;
import io.getunleash.lang.Nullable;
import io.getunleash.repository.AdaptiveFetcher;
import io.getunleash.repository.BackupHandler;
import io.getunleash.repository.FetchTarget;
import io.getunleash.repository.FetchWorker;
import io.getunleash.repository.RepositoryDefinition;
import io.getunleash.repository.ToggleBootstrapProvider;

final class ToggleRepositoryDefinition implements RepositoryDefinition {
    private final UnleashURLs urls;
    @Nullable private final String projectName;
    @Nullable private final String namePrefix;
    private final long fetchInterval;
    private final UnleashFeatureFetcherFactory fetcherFactory;
    private final boolean streaming;
    private final String backupFile;
    @Nullable private final ToggleBootstrapProvider bootstrapProvider;
    private final UnleashSubscriber subscriber;

    ToggleRepositoryDefinition(
            UnleashURLs urls,
            @Nullable String projectName,
            @Nullable String namePrefix,
            long fetchInterval,
            UnleashFeatureFetcherFactory fetcherFactory,
            boolean streaming,
            String backupFile,
            @Nullable ToggleBootstrapProvider bootstrapProvider,
            UnleashSubscriber subscriber) {
        this.urls = urls;
        this.projectName = projectName;
        this.namePrefix = namePrefix;
        this.fetchInterval = fetchInterval;
        this.fetcherFactory = fetcherFactory;
        this.streaming = streaming;
        this.backupFile = backupFile;
        this.bootstrapProvider = bootstrapProvider;
        this.subscriber = subscriber;
    }

    @Nullable
    String getProjectName() {
        return projectName;
    }

    @Nullable
    String getNamePrefix() {
        return namePrefix;
    }

    long getFetchInterval() {
        return fetchInterval;
    }

    boolean isStreaming() {
        return streaming;
    }

    UnleashFeatureFetcherFactory getFetcherFactory() {
        return fetcherFactory;
    }

    @Override
    public FetchTarget getFetchTarget() {
        return new FetchTarget(urls.getFetchTogglesURL(projectName, namePrefix), fetchInterval);
    }

    @Override
    public FetchWorker createFetchWorker(
            UnleashConfig config,
            UnleashEngine engine,
            BackupHandler backupHandler,
            GatedEventEmitter eventEmitter) {
        return new AdaptiveFetcher(config, backupHandler, engine, eventEmitter);
    }

    @Override
    public String getBackupFile() {
        return backupFile;
    }

    @Override
    @Nullable
    public ToggleBootstrapProvider getBootstrapProvider() {
        return bootstrapProvider;
    }

    @Override
    public UnleashSubscriber getSubscriber() {
        return subscriber;
    }
}
