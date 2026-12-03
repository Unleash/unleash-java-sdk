package io.getunleash.metric;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.stubFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;

import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import io.getunleash.engine.MetricsBucket;
import io.getunleash.util.UnleashConfig;
import java.net.URI;
import java.time.Instant;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

public class OkHttpMetricsSenderTest {

    @RegisterExtension
    static WireMockExtension serverMock =
            WireMockExtension.newInstance()
                    .configureStaticDsl(true)
                    .options(wireMockConfig().dynamicPort())
                    .build();

    @ParameterizedTest
    @ValueSource(ints = {202, 429, 500})
    public void should_return_status_code_of_metrics_request(int status) {
        stubFor(post(urlEqualTo("/client/metrics")).willReturn(aResponse().withStatus(status)));

        UnleashConfig config =
                UnleashConfig.builder()
                        .appName("test-app")
                        .unleashAPI(URI.create("http://localhost:" + serverMock.getPort()))
                        .build();

        OkHttpMetricsSender sender = new OkHttpMetricsSender(config);
        MetricsBucket bucket = new MetricsBucket(Instant.now(), Instant.now(), null);

        assertThat(sender.sendMetrics(new ClientMetrics(config, bucket))).isEqualTo(status);
    }
}
