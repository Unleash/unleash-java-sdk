package io.getunleash.util;

import io.getunleash.lang.Nullable;
import io.getunleash.repository.HttpFeatureFetcher;
import io.getunleash.repository.ToggleBootstrapProvider;

public final class DynamicConfigOptions {

    private final long fetchInterval;
    @Nullable private final String backupFile;
    @Nullable private final ToggleBootstrapProvider bootstrapProvider;
    private final DynamicConfigFetcherFactory fetcherFactory;

    private DynamicConfigOptions(Builder builder) {
        this.fetchInterval = builder.fetchInterval;
        this.backupFile = builder.backupFile;
        this.bootstrapProvider = builder.bootstrapProvider;
        this.fetcherFactory = builder.fetcherFactory;
    }

    public static Builder builder() {
        return new Builder();
    }

    public long getFetchInterval() {
        return fetchInterval;
    }

    @Nullable
    public String getBackupFile() {
        return backupFile;
    }

    @Nullable
    public ToggleBootstrapProvider getBootstrapProvider() {
        return bootstrapProvider;
    }

    public DynamicConfigFetcherFactory getFetcherFactory() {
        return fetcherFactory;
    }

    public static final class Builder {
        private long fetchInterval = 60;
        private @Nullable String backupFile;
        private @Nullable ToggleBootstrapProvider bootstrapProvider;
        private DynamicConfigFetcherFactory fetcherFactory = HttpFeatureFetcher::new;

        private Builder() {}

        public Builder fetchInterval(long fetchInterval) {
            this.fetchInterval = fetchInterval;
            return this;
        }

        public Builder backupFile(String backupFile) {
            this.backupFile = backupFile;
            return this;
        }

        public Builder bootstrapProvider(@Nullable ToggleBootstrapProvider bootstrapProvider) {
            this.bootstrapProvider = bootstrapProvider;
            return this;
        }

        /**
         * The {@code unleashFeatureFetcherFactory} of the UnleashConfig only applies to feature
         * toggles, so a custom fetcher has to be set here as well.
         */
        public Builder fetcherFactory(DynamicConfigFetcherFactory fetcherFactory) {
            this.fetcherFactory = fetcherFactory;
            return this;
        }

        public DynamicConfigOptions build() {
            return new DynamicConfigOptions(this);
        }
    }
}
