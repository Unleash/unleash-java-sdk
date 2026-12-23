package io.getunleash;

import static io.getunleash.variant.Variant.DISABLED_VARIANT;

import com.google.gson.Gson;
import io.getunleash.engine.FlatResponse;
import io.getunleash.engine.VariantDef;
import io.getunleash.event.EventDispatcher;
import io.getunleash.impactmetrics.ImpactMetricContext;
import io.getunleash.impactmetrics.ImpactMetricRegistryAndDataSource;
import io.getunleash.impactmetrics.MetricsAPI;
import io.getunleash.impactmetrics.MetricsAPIImpl;
import io.getunleash.impactmetrics.VariantResolver;
import io.getunleash.repository.YggdrasilAdapters;
import io.getunleash.strategy.*;
import io.getunleash.util.UnleashConfig;
import io.getunleash.variant.Variant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.LongAdder;
import java.util.function.BiPredicate;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class DefaultUnleash implements Unleash {
    private static final Gson GSON = new Gson();
    private static final Logger LOGGER = LoggerFactory.getLogger(DefaultUnleash.class);

    private static ConcurrentHashMap<String, LongAdder> initCounts = new ConcurrentHashMap<>();

    private final EngineProxy engineProxy;
    private final UnleashContextProvider contextProvider;
    private final EventDispatcher eventDispatcher;
    private final UnleashConfig config;
    private final MetricsAPI impactMetrics;
    private final ExperimentalOperations experimental = new DefaultExperimental();

    private static EngineProxy defaultToggleRepository(
            UnleashConfig unleashConfig, Strategy... strategies) {
        return new EngineProxyImpl(unleashConfig, strategies);
    }

    public DefaultUnleash(UnleashConfig unleashConfig, Strategy... strategies) {
        this(unleashConfig, defaultToggleRepository(unleashConfig, strategies));
    }

    public DefaultUnleash(UnleashConfig unleashConfig, EngineProxy engineProxy) {
        this(
                unleashConfig,
                engineProxy,
                unleashConfig.getContextProvider(),
                new EventDispatcher(unleashConfig),
                false);
    }

    // Visible for testing
    public DefaultUnleash(
            UnleashConfig unleashConfig,
            EngineProxy engineProxy,
            UnleashContextProvider contextProvider,
            EventDispatcher eventDispatcher) {
        this(unleashConfig, engineProxy, contextProvider, eventDispatcher, false);
    }

    public DefaultUnleash(
            UnleashConfig unleashConfig,
            EngineProxy engineProxy,
            UnleashContextProvider contextProvider,
            EventDispatcher eventDispatcher,
            boolean failOnMultipleInstantiations) {

        this.config = unleashConfig;
        this.engineProxy = engineProxy;
        this.contextProvider = contextProvider;
        this.eventDispatcher = eventDispatcher;

        ImpactMetricRegistryAndDataSource registry = unleashConfig.getImpactMetricsRegistry();
        VariantResolver variantResolver = this::getVariantForImpactMetrics;
        ImpactMetricContext impactMetricsContext = new ImpactMetricContext(unleashConfig);
        this.impactMetrics = new MetricsAPIImpl(registry, variantResolver, impactMetricsContext);

        initCounts.compute(
                config.getClientIdentifier(),
                (key, inits) -> {
                    if (inits != null) {
                        String error =
                                String.format(
                                        "You already have %d clients for AppName [%s] with instanceId: [%s] running. Please double check your code where you are instantiating the Unleash SDK",
                                        inits.sum(),
                                        unleashConfig.getAppName(),
                                        unleashConfig.getInstanceId());
                        if (failOnMultipleInstantiations) {
                            throw new RuntimeException(error);
                        } else {
                            LOGGER.error(error);
                        }
                    }
                    LongAdder a = inits == null ? new LongAdder() : inits;
                    a.increment();
                    return a;
                });
    }

    @Override
    public boolean isEnabled(final String toggleName, final boolean defaultSetting) {
        return isEnabled(toggleName, contextProvider.getContext(), defaultSetting);
    }

    @Override
    public boolean isEnabled(
            final String toggleName, final BiPredicate<String, UnleashContext> fallbackAction) {
        return isEnabled(toggleName, contextProvider.getContext(), fallbackAction);
    }

    @Override
    public boolean isEnabled(
            String toggleName,
            UnleashContext context,
            BiPredicate<String, UnleashContext> fallbackAction) {

        UnleashContext enhancedContext = context.applyStaticFields(config);

        Optional<FlatResponse<Boolean>> response =
                Optional.ofNullable(this.engineProxy.isEnabled(toggleName, enhancedContext));
        boolean enabled =
                response.flatMap(r -> Optional.ofNullable(r.value))
                        .orElseGet(() -> fallbackAction.test(toggleName, enhancedContext));
        eventDispatcher.dispatchToggleEvaluated(toggleName, enabled);
        if (response.map(r -> r.impressionData).orElse(false)) {
            eventDispatcher.dispatchIsEnabledImpression(toggleName, enabled, context);
        }
        return enabled;
    }

    @Override
    public Variant getVariant(String toggleName, UnleashContext context) {
        return getVariant(toggleName, context, DISABLED_VARIANT);
    }

    @Override
    public Variant getVariant(String toggleName) {
        return getVariant(toggleName, contextProvider.getContext());
    }

    @Override
    public Variant getVariant(String toggleName, Variant defaultValue) {
        return getVariant(toggleName, contextProvider.getContext(), defaultValue);
    }

    @Override
    public Variant getVariant(String toggleName, UnleashContext context, Variant defaultValue) {
        Optional<FlatResponse<VariantDef>> response = getVariantResponse(toggleName, context);
        Variant variant = resolveVariant(response, defaultValue);
        eventDispatcher.dispatchToggleEvaluated(toggleName, variant.isFeatureEnabled());
        if (response.map(r -> r.impressionData).orElse(false)) {
            eventDispatcher.dispatchVariantImpression(
                    toggleName, variant.isFeatureEnabled(), context, variant.getName());
        }
        return variant;
    }

    private Variant getVariantForImpactMetrics(String toggleName, UnleashContext context) {
        Optional<FlatResponse<VariantDef>> response = getVariantResponse(toggleName, context);
        return resolveVariant(response, Variant.DISABLED_VARIANT);
    }

    private Optional<FlatResponse<VariantDef>> getVariantResponse(
            String toggleName, UnleashContext context) {
        UnleashContext enhancedContext = context.applyStaticFields(config);
        return Optional.ofNullable(this.engineProxy.getVariant(toggleName, enhancedContext));
    }

    private Variant resolveVariant(
            Optional<FlatResponse<VariantDef>> response, Variant defaultValue) {
        Optional<VariantDef> variantDef = response.map(r -> r.value);
        return YggdrasilAdapters.adapt(variantDef, defaultValue);
    }

    @Override
    public void shutdown() {
        engineProxy.shutdown();
        config.getScheduledExecutor().shutdown();
    }

    @Override
    public MoreOperations more() {
        return new DefaultMore();
    }

    @Override
    public MetricsAPI getImpactMetrics() {
        return impactMetrics;
    }

    @Override
    public ExperimentalOperations experimental() {
        return experimental;
    }

    private class DefaultExperimental implements ExperimentalOperations {
        private final AtomicBoolean warnedNotEnabled = new AtomicBoolean(false);

        @Override
        public <T> T getDynamicConfig(String name, Class<T> type, T fallback) {
            return getDynamicConfig(name, contextProvider.getContext(), type, fallback);
        }

        @Override
        public <T> T getDynamicConfig(
                String name, UnleashContext context, Class<T> type, T fallback) {
            return getDynamicConfig(name, context, json -> GSON.fromJson(json, type), fallback);
        }

        @Override
        public <T> T getDynamicConfig(String name, DynamicConfigReader<T> reader, T fallback) {
            return getDynamicConfig(name, contextProvider.getContext(), reader, fallback);
        }

        @Override
        public <T> T getDynamicConfig(
                String name, UnleashContext context, DynamicConfigReader<T> reader, T fallback) {
            if (config.getDynamicConfigRepositoryDefinition() == null) {
                if (warnedNotEnabled.compareAndSet(false, true)) {
                    LOGGER.warn(
                            "Dynamic configuration is not enabled, so getDynamicConfig always returns the fallback. Enable it with experimentalDynamicConfig on the UnleashConfig builder");
                }
                return fallback;
            }
            Optional<FlatResponse<VariantDef>> response =
                    Optional.ofNullable(
                            engineProxy.getDynamicConfig(name, context.applyStaticFields(config)));
            Optional<ResolvedDynamicConfig<T>> resolved =
                    ResolvedDynamicConfig.from(
                            name, resolveVariant(response, DISABLED_VARIANT), reader);
            resolved.ifPresent(r -> engineProxy.countDynamicConfig(name, r.getVersion()));
            return resolved.map(ResolvedDynamicConfig::getValue).orElse(fallback);
        }
    }

    public class DefaultMore implements MoreOperations {

        @Override
        public List<String> getFeatureToggleNames() {
            return engineProxy
                    .listKnownToggles()
                    .map(FeatureDefinition::getName)
                    .collect(Collectors.toList());
        }

        @Override
        public Optional<FeatureDefinition> getFeatureToggleDefinition(String toggleName) {
            return engineProxy
                    .listKnownToggles()
                    .filter(toggle -> toggle.getName().equals(toggleName))
                    .findFirst();
        }

        @Override
        public List<EvaluatedToggle> evaluateAllToggles() {
            return evaluateAllToggles(contextProvider.getContext());
        }

        @Override
        public List<EvaluatedToggle> evaluateAllToggles(UnleashContext context) {
            return engineProxy
                    .listKnownToggles()
                    .map(FeatureDefinition::getName)
                    .map(
                            toggleName -> {
                                UnleashContext enhancedContext = context.applyStaticFields(config);
                                FlatResponse<VariantDef> response =
                                        engineProxy.getVariant(toggleName, enhancedContext);
                                Optional<VariantDef> variantDef = Optional.of(response.value);
                                Variant variant =
                                        YggdrasilAdapters.adapt(variantDef, DISABLED_VARIANT);
                                return new EvaluatedToggle(
                                        toggleName, variant.isFeatureEnabled(), variant);
                            })
                    .collect(Collectors.toList());
        }
    }
}
