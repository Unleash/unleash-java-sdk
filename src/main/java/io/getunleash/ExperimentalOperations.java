package io.getunleash;

/** These operations may change or be removed in any release. */
public interface ExperimentalOperations {

    default <T> T getDynamicConfig(String name, Class<T> type, T fallback) {
        return getDynamicConfig(name, UnleashContext.builder().build(), type, fallback);
    }

    /**
     * @param fallback returned when configurations are not enabled or not loaded, when the
     *     configuration is unknown, and when its value cannot be read as the given type. Properties
     *     missing from the value are not filled in from it.
     */
    <T> T getDynamicConfig(String name, UnleashContext context, Class<T> type, T fallback);

    default <T> T getDynamicConfig(String name, DynamicConfigReader<T> reader, T fallback) {
        return getDynamicConfig(name, UnleashContext.builder().build(), reader, fallback);
    }

    /**
     * For types that Gson cannot read, such as those the server generates for Jackson.
     *
     * @param reader called on every read
     * @param fallback also returned when the reader throws or returns null
     */
    <T> T getDynamicConfig(
            String name, UnleashContext context, DynamicConfigReader<T> reader, T fallback);
}
