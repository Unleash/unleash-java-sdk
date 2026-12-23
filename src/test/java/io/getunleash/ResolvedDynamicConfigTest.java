package io.getunleash;

import static org.assertj.core.api.Assertions.assertThat;

import com.google.gson.Gson;
import io.getunleash.lang.Nullable;
import io.getunleash.variant.Payload;
import io.getunleash.variant.Variant;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class ResolvedDynamicConfigTest {

    private static Variant variant(String name, String type, @Nullable String value) {
        return new Variant(name, new Payload(type, value), true, true);
    }

    private static <T> DynamicConfigReader<T> gson(Class<T> type) {
        return json -> new Gson().fromJson(json, type);
    }

    @Test
    void should_read_value_and_version() {
        ResolvedDynamicConfig<?> resolved =
                ResolvedDynamicConfig.from(
                                "cfg", variant("3:value", "json", "{\"a\":\"b\"}"), gson(Map.class))
                        .get();

        assertThat(resolved.getValue()).isEqualTo(Map.of("a", "b"));
        assertThat(resolved.getVersion()).isEqualTo("3");
    }

    @Test
    void should_read_primitives_and_arrays() {
        assertThat(
                        ResolvedDynamicConfig.from(
                                        "cfg", variant("1:value", "json", "42"), gson(int.class))
                                .get()
                                .getValue())
                .isEqualTo(42);
        assertThat(
                        ResolvedDynamicConfig.from(
                                        "cfg",
                                        variant("1:value", "json", "[\"a\",\"b\"]"),
                                        gson(String[].class))
                                .get()
                                .getValue())
                .containsExactly("a", "b");
    }

    static Stream<Arguments> unreadable() {
        return Stream.of(
                Arguments.of("disabled variant", Variant.DISABLED_VARIANT),
                Arguments.of("no payload", new Variant("3:value", (Payload) null, true, true)),
                Arguments.of("non-JSON payload", variant("3:value", "string", "{}")),
                Arguments.of("no version in the name", variant("value", "json", "{}")),
                Arguments.of("malformed JSON", variant("3:value", "json", "{")),
                Arguments.of("null value", variant("3:value", "json", "null")),
                Arguments.of("JSON of another type", variant("3:value", "json", "[1]")));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("unreadable")
    void should_be_empty_for(String description, Variant variant) {
        assertThat(ResolvedDynamicConfig.from("cfg", variant, gson(Map.class))).isEmpty();
    }
}
