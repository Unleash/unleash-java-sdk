package io.getunleash.repository;

import java.net.URL;

public final class FetchTarget {
    private final URL url;
    private final long intervalSeconds;

    public FetchTarget(URL url, long intervalSeconds) {
        this.url = url;
        this.intervalSeconds = intervalSeconds;
    }

    public URL getUrl() {
        return url;
    }

    public long getIntervalSeconds() {
        return intervalSeconds;
    }

    public String getIntervalMillis() {
        return String.valueOf(intervalSeconds * 1000);
    }
}
