package io.getunleash.metric;

import io.getunleash.engine.FeatureCount;
import io.getunleash.engine.MetricsBucket;
import java.time.Instant;
import java.util.Map;

public class DynamicConfigMetricsBucket extends MetricsBucket {

    private final Map<String, Map<String, Long>> dynamicConfigs;

    DynamicConfigMetricsBucket(
            Instant start,
            Instant stop,
            Map<String, FeatureCount> toggles,
            Map<String, Map<String, Long>> dynamicConfigs) {
        super(start, stop, toggles);
        this.dynamicConfigs = dynamicConfigs;
    }

    public Map<String, Map<String, Long>> getDynamicConfigs() {
        return dynamicConfigs;
    }
}
