package io.getunleash.repository;

import io.getunleash.engine.UnleashEngine;
import io.getunleash.event.GatedEventEmitter;
import io.getunleash.event.UnleashSubscriber;
import io.getunleash.lang.Nullable;
import io.getunleash.util.UnleashConfig;

public interface RepositoryDefinition {
    FetchTarget getFetchTarget();

    FetchWorker createFetchWorker(
            UnleashConfig config,
            UnleashEngine engine,
            BackupHandler backupHandler,
            GatedEventEmitter eventEmitter);

    String getBackupFile();

    @Nullable
    ToggleBootstrapProvider getBootstrapProvider();

    UnleashSubscriber getSubscriber();
}
