package io.getunleash;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.github.tomakehurst.wiremock.http.Fault;
import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import com.google.gson.JsonParser;
import io.getunleash.event.ClientFeaturesResponse;
import io.getunleash.event.FeatureSet;
import io.getunleash.event.UnleashReady;
import io.getunleash.event.UnleashSubscriber;
import io.getunleash.repository.OkHttpFeatureFetcher;
import io.getunleash.util.DynamicConfigOptions;
import io.getunleash.util.ResourceReader;
import io.getunleash.util.UnleashConfig;
import io.getunleash.util.UnleashScheduledExecutor;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.api.io.TempDir;

class DynamicConfigTest {

    private static final String FLAGS =
            "{\"version\":2,\"features\":[{\"name\":\"feature\",\"enabled\":true,\"strategies\":[{\"name\":\"default\"}]}]}";
    private static final String CONFIGS =
            ResourceReader.readResourceAsString("dynamic-configs.json");
    private static final Routing FALLBACK = new Routing("fallback", 1);

    @RegisterExtension
    static WireMockExtension serverMock =
            WireMockExtension.newInstance()
                    .configureStaticDsl(true)
                    .options(wireMockConfig().dynamicPort())
                    .build();

    @TempDir Path backupDir;

    private final ManualExecutor executor = new ManualExecutor();
    private final RecordingSubscriber subscriber = new RecordingSubscriber();

    @BeforeEach
    void stubServer() {
        stubFor(get(urlPathEqualTo("/api/client/features")).willReturn(okJson(FLAGS)));
        stubFor(get("/api/client/dynamic-configs").willReturn(okJson(CONFIGS)));
        stubFor(post("/api/client/register").willReturn(ok()));
        stubFor(post("/api/client/metrics").willReturn(ok()));
    }

    private UnleashConfig.Builder config() {
        return UnleashConfig.builder()
                .appName("foo")
                .unleashAPI("http://localhost:" + serverMock.getPort() + "/api")
                .backupFile(backupDir.resolve("flags.json").toString())
                .fetchTogglesInterval(15)
                .sendMetricsInterval(30)
                .scheduledExecutor(executor)
                .subscriber(subscriber);
    }

    private static UnleashContext with(String property, String value) {
        return UnleashContext.builder().addProperty(property, value).build();
    }

    private static String model(Unleash unleash, UnleashContext context) {
        return unleash.experimental()
                .getDynamicConfig("llm-routing", context, Routing.class, FALLBACK)
                .model;
    }

    private static String model(Unleash unleash) {
        return model(unleash, UnleashContext.builder().build());
    }

    @Test
    void should_serve_the_value_matching_the_context() {
        Unleash unleash = new DefaultUnleash(config().experimentalDynamicConfig().build());

        assertThat(model(unleash, with("region", "eu"))).isEqualTo("haiku");
        assertThat(model(unleash, with("tier", "free"))).isEqualTo("haiku-mini");
        assertThat(model(unleash)).isEqualTo("sonnet");
    }

    @Test
    void should_use_the_context_provider_when_no_context_is_given() {
        Unleash unleash =
                new DefaultUnleash(
                        config().unleashContextProvider(() -> with("region", "eu"))
                                .experimentalDynamicConfig()
                                .build());

        Routing routing =
                unleash.experimental().getDynamicConfig("llm-routing", Routing.class, FALLBACK);

        assertThat(routing.model).isEqualTo("haiku");
        assertThat(routing.maxTokens).isEqualTo(100);
    }

    @Test
    void should_read_the_value_with_the_given_reader() {
        Unleash unleash =
                new DefaultUnleash(
                        config().unleashContextProvider(() -> with("region", "eu"))
                                .experimentalDynamicConfig()
                                .build());
        DynamicConfigReader<String> reader =
                json -> JsonParser.parseString(json).getAsJsonObject().get("model").getAsString();

        ExperimentalOperations experimental = unleash.experimental();
        assertThat(experimental.getDynamicConfig("llm-routing", reader, "fallback"))
                .isEqualTo("haiku");
        assertThat(
                        experimental.getDynamicConfig(
                                "llm-routing", with("tier", "free"), reader, "fallback"))
                .isEqualTo("haiku-mini");
    }

    @Test
    void should_fall_back_and_not_count_the_version_when_the_reader_fails() {
        Unleash unleash = new DefaultUnleash(config().experimentalDynamicConfig().build());
        DynamicConfigReader<String> failing =
                json -> {
                    throw new IOException("does not match");
                };

        assertThat(unleash.experimental().getDynamicConfig("llm-routing", failing, "fallback"))
                .isEqualTo("fallback");
        assertThat(unleash.experimental().getDynamicConfig("llm-routing", json -> null, "fallback"))
                .isEqualTo("fallback");

        unleash.isEnabled("feature");
        executor.runInterval(30);
        verify(
                1,
                postRequestedFor(urlEqualTo("/api/client/metrics"))
                        .withRequestBody(notContaining("dynamicConfigs")));
    }

    @Test
    void should_keep_flags_and_configurations_apart() {
        Unleash unleash = new DefaultUnleash(config().experimentalDynamicConfig().build());

        assertThat(unleash.experimental().getDynamicConfig("unknown", Routing.class, FALLBACK))
                .isSameAs(FALLBACK);
        assertThat(unleash.experimental().getDynamicConfig("feature", Routing.class, FALLBACK))
                .isSameAs(FALLBACK);
        assertThat(unleash.isEnabled("feature")).isTrue();
        assertThat(unleash.isEnabled("llm-routing")).isFalse();
        assertThat(unleash.more().getFeatureToggleNames()).containsExactly("feature");
    }

    @Test
    void should_fall_back_and_not_poll_when_not_enabled() {
        Unleash unleash = new DefaultUnleash(config().build());

        assertThat(model(unleash)).isEqualTo("fallback");
        assertThat(subscriber.events).contains("ready");
        verify(0, getRequestedFor(urlEqualTo("/api/client/dynamic-configs")));
    }

    @Test
    void should_poll_configurations_on_their_own_interval_without_flag_filters() {
        new DefaultUnleash(
                config().projectName("p")
                        .namePrefix("n")
                        .experimentalDynamicConfig(
                                DynamicConfigOptions.builder().fetchInterval(120).build())
                        .build());
        executor.runInterval(15);
        executor.runInterval(15);

        verify(3, getRequestedFor(urlEqualTo("/api/client/features?project=p&namePrefix=n")));
        verify(
                1,
                getRequestedFor(urlEqualTo("/api/client/dynamic-configs"))
                        .withHeader("UNLEASH-INTERVAL", equalTo("120000")));
    }

    @Test
    void should_keep_serving_when_configurations_are_not_modified() {
        stubFor(
                get("/api/client/dynamic-configs")
                        .willReturn(okJson(CONFIGS).withHeader("ETag", "\"42:v1\"")));
        stubFor(
                get("/api/client/dynamic-configs")
                        .withHeader("If-None-Match", equalTo("\"42:v1\""))
                        .willReturn(aResponse().withStatus(304)));
        Unleash unleash = new DefaultUnleash(config().experimentalDynamicConfig().build());

        executor.runInterval(60);

        verify(
                1,
                getRequestedFor(urlEqualTo("/api/client/dynamic-configs"))
                        .withHeader("If-None-Match", equalTo("\"42:v1\"")));
        assertThat(model(unleash)).isEqualTo("sonnet");
    }

    @Test
    void should_be_ready_once_when_both_flags_and_configurations_are_fetched() {
        stubFor(get("/api/client/dynamic-configs").willReturn(serverError()));
        Unleash unleash = new DefaultUnleash(config().experimentalDynamicConfig().build());

        assertThat(unleash.isEnabled("feature")).isTrue();
        assertThat(subscriber.events).doesNotContain("ready");

        stubFor(get("/api/client/dynamic-configs").willReturn(okJson(CONFIGS)));
        executor.runInterval(60);
        executor.runInterval(60);

        assertThat(subscriber.events).containsOnlyOnce("ready");
    }

    @Test
    void should_not_publish_toggle_events_for_configurations() {
        new DefaultUnleash(config().experimentalDynamicConfig().build());

        assertThat(subscriber.events).containsExactly("fetched", "backed up", "ready");
    }

    @Test
    void should_publish_configuration_errors() {
        stubFor(
                get("/api/client/dynamic-configs")
                        .willReturn(aResponse().withFault(Fault.CONNECTION_RESET_BY_PEER)));

        new DefaultUnleash(config().experimentalDynamicConfig().build());

        assertThat(subscriber.events).containsExactly("fetched", "backed up", "error");
    }

    @Test
    void should_fetch_configurations_synchronously_on_initialisation() {
        stubFor(get("/api/client/dynamic-configs").willReturn(serverError()));

        assertThatThrownBy(
                        () ->
                                new DefaultUnleash(
                                        config().synchronousFetchOnInitialisation(true)
                                                .experimentalDynamicConfig()
                                                .build()))
                .isInstanceOf(UnleashException.class);
    }

    @Test
    void should_stop_polling_flags_when_configurations_fail_synchronous_initialisation() {
        stubFor(get("/api/client/dynamic-configs").willReturn(serverError()));
        UnleashConfig config =
                config().synchronousFetchOnInitialisation(true).experimentalDynamicConfig().build();
        assertThatThrownBy(() -> new DefaultUnleash(config)).isInstanceOf(UnleashException.class);

        executor.runInterval(15);

        verify(1, getRequestedFor(urlEqualTo("/api/client/features")));
    }

    @Test
    void should_be_ready_when_flags_are_streamed_and_configurations_polled() throws Exception {
        stubFor(
                get("/api/client/streaming")
                        .willReturn(
                                ok("event: unleash-connected\ndata: "
                                                + "{\"events\":[{\"type\":\"hydration\",\"eventId\":1,\"features\":[{\"name\":\"feature\",\"enabled\":true,\"strategies\":[]}],\"segments\":[]}]}"
                                                + "\n\n")
                                        .withHeader("Content-Type", "text/event-stream")));
        CountDownLatch ready = new CountDownLatch(1);
        Unleash unleash =
                new DefaultUnleash(
                        config().experimentalStreamingMode()
                                .experimentalDynamicConfig()
                                .subscriber(
                                        new UnleashSubscriber() {
                                            @Override
                                            public void onReady(UnleashReady unleashReady) {
                                                ready.countDown();
                                            }
                                        })
                                .build());

        assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
        assertThat(unleash.isEnabled("feature")).isTrue();
        assertThat(model(unleash)).isEqualTo("sonnet");
        verify(0, getRequestedFor(urlPathEqualTo("/api/client/features")));
        unleash.shutdown();
    }

    @Test
    void should_back_up_next_to_the_flags_and_restore() throws Exception {
        new DefaultUnleash(config().experimentalDynamicConfig().build());

        assertThat(Files.readString(backupDir.resolve("flags.json"))).isEqualTo(FLAGS);
        assertThat(backupDir.resolve("flags-dynamic-configs.json")).exists();

        stubFor(get("/api/client/dynamic-configs").willReturn(serverError()));
        Unleash restarted = new DefaultUnleash(config().experimentalDynamicConfig().build());

        assertThat(model(restarted)).isEqualTo("sonnet");
    }

    @Test
    void should_use_the_configured_backup_file() {
        Path backupFile = backupDir.resolve("custom.json");
        new DefaultUnleash(
                config().experimentalDynamicConfig(
                                DynamicConfigOptions.builder()
                                        .backupFile(backupFile.toString())
                                        .build())
                        .build());

        assertThat(backupFile).exists();
        assertThat(backupDir.resolve("flags-dynamic-configs.json")).doesNotExist();
    }

    @Test
    void should_bootstrap_configurations_separately_from_flags() {
        stubFor(get("/api/client/dynamic-configs").willReturn(serverError()));
        Unleash unleash =
                new DefaultUnleash(
                        config().experimentalDynamicConfig(
                                        DynamicConfigOptions.builder()
                                                .bootstrapProvider(() -> Optional.of(CONFIGS))
                                                .build())
                                .build());

        assertThat(model(unleash)).isEqualTo("sonnet");
    }

    @Test
    void should_fetch_configurations_with_the_configured_fetcher() {
        Unleash unleash =
                new DefaultUnleash(
                        config().experimentalDynamicConfig(
                                        DynamicConfigOptions.builder()
                                                .fetcherFactory(OkHttpFeatureFetcher::new)
                                                .build())
                                .build());

        assertThat(model(unleash)).isEqualTo("sonnet");
        verify(
                getRequestedFor(urlEqualTo("/api/client/dynamic-configs"))
                        .withHeader("User-Agent", equalTo("foo"))
                        .withHeader("UNLEASH-INTERVAL", equalTo("60000")));
    }

    @Test
    void should_report_served_versions_and_no_toggles() {
        Unleash unleash = new DefaultUnleash(config().experimentalDynamicConfig().build());
        model(unleash);
        model(unleash, with("region", "eu"));
        unleash.experimental().getDynamicConfig("unknown", Routing.class, FALLBACK);
        unleash.experimental().getDynamicConfig("llm-routing", Integer.class, 1);

        executor.runInterval(30);

        verify(
                1,
                postRequestedFor(urlEqualTo("/api/client/metrics"))
                        .withRequestBody(
                                matchingJsonPath(
                                        "$.bucket.dynamicConfigs",
                                        equalToJson("{\"llm-routing\":{\"3\":2}}")))
                        .withRequestBody(matchingJsonPath("$.bucket.toggles", equalToJson("{}")))
                        .withRequestBody(matchingJsonPath("$.bucket.start"))
                        .withRequestBody(matchingJsonPath("$.bucket.stop")));
    }

    @Test
    void should_leave_dynamic_configs_out_of_metrics_when_none_were_served() {
        Unleash unleash = new DefaultUnleash(config().experimentalDynamicConfig().build());
        unleash.isEnabled("feature");

        executor.runInterval(30);

        verify(
                1,
                postRequestedFor(urlEqualTo("/api/client/metrics"))
                        .withRequestBody(matchingJsonPath("$.bucket.toggles.feature"))
                        .withRequestBody(notContaining("dynamicConfigs")));
    }

    @Test
    void should_report_versions_again_after_a_failed_report() {
        Unleash unleash = new DefaultUnleash(config().experimentalDynamicConfig().build());
        stubFor(post("/api/client/metrics").willReturn(serverError()));
        model(unleash);
        executor.runInterval(30);

        stubFor(post("/api/client/metrics").willReturn(ok()));
        resetAllRequests();
        model(unleash);
        executor.runInterval(30); // skipped, backing off
        executor.runInterval(30);

        verify(
                1,
                postRequestedFor(urlEqualTo("/api/client/metrics"))
                        .withRequestBody(
                                matchingJsonPath(
                                        "$.bucket.dynamicConfigs",
                                        equalToJson("{\"llm-routing\":{\"3\":2}}"))));
    }

    static class Routing {
        final String model;
        final int maxTokens;

        Routing(String model, int maxTokens) {
            this.model = model;
            this.maxTokens = maxTokens;
        }
    }

    private static class ManualExecutor implements UnleashScheduledExecutor {
        private final List<Runnable> commands = new ArrayList<>();
        private final List<Long> periods = new ArrayList<>();

        @Override
        public void setInterval(Runnable command, long initialDelaySec, long periodSec) {
            commands.add(command);
            periods.add(periodSec);
        }

        @Override
        public Future<Void> scheduleOnce(Runnable runnable) {
            runnable.run();
            return CompletableFuture.completedFuture(null);
        }

        void runInterval(long periodSec) {
            assertThat(periods).contains(periodSec);
            for (int i = 0; i < commands.size(); i++) {
                if (periods.get(i) == periodSec) {
                    commands.get(i).run();
                }
            }
        }
    }

    private static class RecordingSubscriber implements UnleashSubscriber {
        private final List<String> events = new ArrayList<>();

        @Override
        public void onReady(UnleashReady unleashReady) {
            events.add("ready");
        }

        @Override
        public void onError(UnleashException unleashException) {
            events.add("error");
        }

        @Override
        public void togglesFetched(ClientFeaturesResponse toggleResponse) {
            events.add("fetched");
        }

        @Override
        public void featuresBackedUp(FeatureSet featureCollection) {
            events.add("backed up");
        }
    }
}
