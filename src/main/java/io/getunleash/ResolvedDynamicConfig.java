package io.getunleash;

import io.getunleash.lang.Nullable;
import io.getunleash.variant.Payload;
import io.getunleash.variant.Variant;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

final class ResolvedDynamicConfig<T> {
    private static final Logger LOGGER = LoggerFactory.getLogger(ResolvedDynamicConfig.class);

    // The server names each value variant "<version>:<label>"
    private static final Pattern VARIANT_NAME = Pattern.compile("^(\\d+):");

    private final T value;
    private final String version;

    private ResolvedDynamicConfig(T value, String version) {
        this.value = value;
        this.version = version;
    }

    static <T> Optional<ResolvedDynamicConfig<T>> from(
            String name, Variant variant, DynamicConfigReader<T> reader) {
        Matcher version = VARIANT_NAME.matcher(variant.getName());
        if (!variant.isEnabled() || !version.find()) {
            return Optional.empty();
        }
        return variant.getPayload()
                .filter(payload -> "json".equals(payload.getType()))
                .map(Payload::getValue)
                .map(json -> read(name, json, reader))
                .map(value -> new ResolvedDynamicConfig<>(value, version.group(1)));
    }

    @Nullable
    private static <T> T read(String name, String json, DynamicConfigReader<T> reader) {
        try {
            return reader.read(json);
        } catch (Exception e) {
            LOGGER.warn("Could not read dynamic configuration {}", name, e);
            return null;
        }
    }

    T getValue() {
        return value;
    }

    String getVersion() {
        return version;
    }
}
