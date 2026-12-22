package io.getunleash;

import io.getunleash.engine.FlatResponse;
import io.getunleash.engine.VariantDef;
import io.getunleash.lang.Nullable;
import io.getunleash.metric.UnleashMetricService;
import io.getunleash.repository.FeatureRepository;

public interface EngineProxy extends FeatureRepository, UnleashMetricService {

    @Nullable
    default FlatResponse<VariantDef> getDynamicConfig(String name, UnleashContext context) {
        return null;
    }
}
