package io.getunleash.metric;

import io.getunleash.engine.MetricsBucket;
import io.getunleash.lang.Nullable;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

class DynamicConfigCounter {

    // The inner maps are only touched inside compute, so a concurrent drain never loses a count
    private final ConcurrentHashMap<String, Map<String, Long>> counts = new ConcurrentHashMap<>();
    private volatile Instant start = Instant.now();

    void count(String name, String version) {
        add(name, Map.of(version, 1L));
    }

    Snapshot drain() {
        Map<String, Map<String, Long>> drained = new HashMap<>();
        for (String name : counts.keySet()) {
            Map<String, Long> versions = counts.remove(name);
            if (versions != null) {
                drained.put(name, versions);
            }
        }
        Snapshot snapshot = new Snapshot(start, Instant.now(), drained);
        start = snapshot.stop;
        return snapshot;
    }

    void restore(Snapshot snapshot) {
        snapshot.counts.forEach(this::add);
        start = snapshot.start;
    }

    private void add(String name, Map<String, Long> versions) {
        counts.compute(
                name,
                (key, existing) -> {
                    Map<String, Long> merged = existing == null ? new HashMap<>() : existing;
                    versions.forEach((version, count) -> merged.merge(version, count, Long::sum));
                    return merged;
                });
    }

    static class Snapshot {
        private final Instant start;
        private final Instant stop;
        private final Map<String, Map<String, Long>> counts;

        private Snapshot(Instant start, Instant stop, Map<String, Map<String, Long>> counts) {
            this.start = start;
            this.stop = stop;
            this.counts = counts;
        }

        @Nullable
        MetricsBucket addTo(@Nullable MetricsBucket bucket) {
            if (counts.isEmpty()) {
                return bucket;
            }
            // the engine has no bucket when no toggles were evaluated
            return new DynamicConfigMetricsBucket(
                    start, stop, bucket == null ? Map.of() : bucket.getToggles(), counts);
        }
    }
}
