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
}
