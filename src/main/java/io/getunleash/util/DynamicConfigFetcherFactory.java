package io.getunleash.util;

import io.getunleash.repository.FeatureFetcher;
import io.getunleash.repository.FetchTarget;
import java.util.function.BiFunction;

public interface DynamicConfigFetcherFactory
        extends BiFunction<UnleashConfig, FetchTarget, FeatureFetcher> {}
