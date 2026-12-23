package io.getunleash;

import io.getunleash.engine.FlatResponse;
import io.getunleash.engine.UnleashEngine;
import io.getunleash.engine.VariantDef;
import io.getunleash.event.ReadyCountdown;
import io.getunleash.lang.Nullable;
import io.getunleash.metric.UnleashMetricService;
import io.getunleash.metric.UnleashMetricServiceImpl;
import io.getunleash.repository.FeatureRepository;
import io.getunleash.repository.RepositoryDefinition;
import io.getunleash.repository.RepositoryFactory;
import io.getunleash.repository.YggdrasilAdapters;
import io.getunleash.strategy.Strategy;
import io.getunleash.util.UnleashConfig;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public class EngineProxyImpl implements EngineProxy {

    UnleashEngine unleashEngine;
    FeatureRepository featureRepository;
    @Nullable private final FeatureRepository dynamicConfigRepository;
    UnleashMetricService metricService;

    public EngineProxyImpl(UnleashConfig unleashConfig, Strategy... strategies) {
        Map<String, Strategy> strategyMap = buildStrategyMap(strategies);

        this.unleashEngine = buildEngine(unleashConfig, strategyMap);

        RepositoryDefinition dynamicConfigs = unleashConfig.getDynamicConfigRepositoryDefinition();
        ReadyCountdown readyCountdown = new ReadyCountdown(dynamicConfigs == null ? 1 : 2);
        this.featureRepository =
                RepositoryFactory.create(
                        unleashConfig,
                        unleashConfig.getToggleRepositoryDefinition(),
                        unleashEngine,
                        readyCountdown);
        try {
            // A separate engine keeps configurations out of the toggles and their metrics
            this.dynamicConfigRepository =
                    dynamicConfigs == null
                            ? null
                            : RepositoryFactory.create(
                                    unleashConfig,
                                    dynamicConfigs,
                                    buildEngine(unleashConfig, strategyMap),
                                    readyCountdown);
        } catch (RuntimeException e) {
            this.featureRepository.shutdown();
            throw e;
        }
        this.metricService =
                new UnleashMetricServiceImpl(
                        unleashConfig, unleashConfig.getScheduledExecutor(), this.unleashEngine);

        metricService.register(strategyMap.keySet());
    }

    @Override
    public FlatResponse<Boolean> isEnabled(String toggleName, UnleashContext context) {
        return this.featureRepository.isEnabled(toggleName, context);
    }

    @Override
    public FlatResponse<VariantDef> getVariant(String toggleName, UnleashContext context) {
        return this.featureRepository.getVariant(toggleName, context);
    }

    @Override
    @Nullable
    public FlatResponse<VariantDef> getDynamicConfig(String name, UnleashContext context) {
        return dynamicConfigRepository == null
                ? null
                : dynamicConfigRepository.getVariant(name, context);
    }

    @Override
    public void countDynamicConfig(String name, String version) {
        this.metricService.countDynamicConfig(name, version);
    }

    @Override
    public void register(Set<String> strategies) {
        this.metricService.register(strategies);
    }

    @Override
    public Stream<FeatureDefinition> listKnownToggles() {
        return this.featureRepository.listKnownToggles();
    }

    @Override
    public void shutdown() {
        this.featureRepository.shutdown();
        if (dynamicConfigRepository != null) {
            dynamicConfigRepository.shutdown();
        }
    }

    private static UnleashEngine buildEngine(
            UnleashConfig unleashConfig, Map<String, Strategy> strategies) {
        return new UnleashEngine(
                strategies.values().stream()
                        .map(YggdrasilAdapters::adapt)
                        .collect(Collectors.toList()),
                Optional.ofNullable(unleashConfig.getFallbackStrategy())
                        .map(YggdrasilAdapters::adapt)
                        .orElse(null));
    }

    private static Map<String, Strategy> buildStrategyMap(@Nullable Strategy[] strategies) {
        Map<String, Strategy> map = new HashMap<>();

        if (strategies != null) {
            for (Strategy strategy : strategies) {
                map.put(strategy.getName(), strategy);
            }
        }

        return map;
    }
}
