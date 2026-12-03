package io.getunleash.metric;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.stubFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;

import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import io.getunleash.util.UnleashConfig;
import java.net.URI;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.HashSet;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

public class OkHttpMetricsSenderTimeoutTest {

    @RegisterExtension
    static WireMockExtension serverMock =
            WireMockExtension.newInstance()
                    .configureStaticDsl(true)
                    .options(wireMockConfig().dynamicPort())
                    .build();

    @Test
    public void should_complete_a_post_slower_than_the_connect_timeout() {
        // registerClient and sendMetrics share this client. A response slower than the connect
        // timeout and faster than the read timeout must succeed.
        stubFor(
                post(urlEqualTo("/client/register"))
                        .willReturn(aResponse().withStatus(202).withFixedDelay(2_500)));

        URI uri = URI.create("http://localhost:" + serverMock.getPort());
        UnleashConfig config =
                UnleashConfig.builder()
                        .appName("test-app")
                        .unleashAPI(uri)
                        .sendMetricsConnectTimeout(Duration.ofSeconds(1))
                        .sendMetricsReadTimeout(Duration.ofSeconds(8))
                        .build();

        int status =
                new OkHttpMetricsSender(config)
                        .registerClient(
                                new ClientRegistration(
                                        config, LocalDateTime.now(), new HashSet<>()));

        assertThat(status).isEqualTo(202);
    }
}
