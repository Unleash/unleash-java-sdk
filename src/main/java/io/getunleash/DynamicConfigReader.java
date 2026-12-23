package io.getunleash;

/** Reads the JSON value of a dynamic configuration. */
@FunctionalInterface
public interface DynamicConfigReader<T> {
    T read(String json) throws Exception;
}
