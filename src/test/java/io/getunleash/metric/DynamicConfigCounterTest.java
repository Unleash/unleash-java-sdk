package io.getunleash.metric;

import static org.assertj.core.api.Assertions.assertThat;

import io.getunleash.engine.MetricsBucket;
import java.util.Map;
import org.junit.jupiter.api.Test;

class DynamicConfigCounterTest {

    private final DynamicConfigCounter counter = new DynamicConfigCounter();

    @Test
    void should_cover_the_original_period_after_restoring_counts() {
        counter.count("cfg", "1");
        DynamicConfigCounter.Snapshot failed = counter.drain();
        MetricsBucket failedBucket = failed.addTo(null);

        counter.restore(failed);
        counter.count("cfg", "2");
        DynamicConfigMetricsBucket retried =
                (DynamicConfigMetricsBucket) counter.drain().addTo(null);

        assertThat(retried.getStart()).isEqualTo(failedBucket.getStart());
        assertThat(retried.getDynamicConfigs()).isEqualTo(Map.of("cfg", Map.of("1", 1L, "2", 1L)));
    }
}
