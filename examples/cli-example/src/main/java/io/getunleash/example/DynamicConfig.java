package io.getunleash.example;

import static io.getunleash.example.AdvancedConstraints.getOrElse;

import io.getunleash.DefaultUnleash;
import io.getunleash.Unleash;
import io.getunleash.UnleashContext;
import io.getunleash.util.DynamicConfigOptions;
import io.getunleash.util.UnleashConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Needs an Unleash server that serves dynamic configurations, and a client token for an environment
 * with a configuration named llm-routing. Run it with
 * {@code java -cp "build/install/cli-example/lib/*" io.getunleash.example.DynamicConfig}.
 */
public class DynamicConfig {
    private static final Logger LOGGER = LoggerFactory.getLogger(DynamicConfig.class);

    record LlmRouting(String model, int maxTokens) {}

    public static void main(String[] args) throws InterruptedException {
        String apiToken = System.getenv("UNLEASH_API_TOKEN");
        if (apiToken == null) {
            throw new IllegalStateException("Set UNLEASH_API_TOKEN to a client token for the environment to read");
        }
        UnleashConfig config = UnleashConfig.builder()
            .appName("client-example.dynamic-config.java")
            .unleashAPI(getOrElse("UNLEASH_API_URL", "http://localhost:4242/api"))
            .apiKey(apiToken)
            .synchronousFetchOnInitialisation(true)
            .experimentalDynamicConfig(DynamicConfigOptions.builder().fetchInterval(5).build())
            .build();
        Unleash unleash = new DefaultUnleash(config);
        UnleashContext context = UnleashContext.builder().userId("1232").build();
        LlmRouting fallback = new LlmRouting("fallback-model", 1);
        while (true) {
            LlmRouting routing = unleash.experimental()
                .getDynamicConfig("llm-routing", context, LlmRouting.class, fallback);
            LOGGER.info("llm-routing: {}", routing);
            Thread.sleep(2000);
        }
    }
}
