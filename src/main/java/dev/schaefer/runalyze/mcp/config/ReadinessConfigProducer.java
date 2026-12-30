package dev.schaefer.runalyze.mcp.config;

import dev.schaefer.runalyze.mcp.domain.MetricGroup;
import io.quarkus.runtime.Startup;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.util.Optional;

/**
 * Binds and validates the readiness formula configuration during application startup.
 *
 * <p>Invalid weights, thresholds, hard-session rules, trend coverage or required metric
 * groups cause construction to fail, which prevents the application from starting.
 */
@Startup
@ApplicationScoped
public class ReadinessConfigProducer {

    private final ReadinessConfig config;

    @Inject
    public ReadinessConfigProducer(
            @ConfigProperty(
                    name = "coach.readiness.weight.sleep",
                    defaultValue = ReadinessConfig.DEFAULT_SLEEP_WEIGHT)
            double sleepWeight,
            @ConfigProperty(
                    name = "coach.readiness.weight.hrv",
                    defaultValue = ReadinessConfig.DEFAULT_HRV_WEIGHT)
            double hrvWeight,
            @ConfigProperty(
                    name = "coach.readiness.weight.load",
                    defaultValue = ReadinessConfig.DEFAULT_LOAD_WEIGHT)
            double loadWeight,
            @ConfigProperty(
                    name = "coach.readiness.weight.sleep-trend",
                    defaultValue = ReadinessConfig.DEFAULT_SLEEP_TREND_WEIGHT)
            double sleepTrendWeight,
            @ConfigProperty(
                    name = "coach.readiness.weight.hrv-trend",
                    defaultValue = ReadinessConfig.DEFAULT_HRV_TREND_WEIGHT)
            double hrvTrendWeight,
            @ConfigProperty(
                    name = "coach.readiness.threshold.high",
                    defaultValue = ReadinessConfig.DEFAULT_HIGH_THRESHOLD)
            int highThreshold,
            @ConfigProperty(
                    name = "coach.readiness.threshold.moderate",
                    defaultValue = ReadinessConfig.DEFAULT_MODERATE_THRESHOLD)
            int moderateThreshold,
            @ConfigProperty(
                    name = "coach.readiness.hard-session.penalty",
                    defaultValue = ReadinessConfig.DEFAULT_HARD_SESSION_PENALTY)
            double hardSessionPenalty,
            @ConfigProperty(
                    name = "coach.readiness.hard-session.duration-minutes",
                    defaultValue = ReadinessConfig.DEFAULT_HARD_SESSION_DURATION_MINUTES)
            int hardSessionDurationMinutes,
            @ConfigProperty(
                    name = "coach.readiness.hard-session.load",
                    defaultValue = ReadinessConfig.DEFAULT_HARD_SESSION_LOAD_THRESHOLD)
            double hardSessionLoadThreshold,
            @ConfigProperty(
                    name = "coach.readiness.trend.min-valid-days",
                    defaultValue = ReadinessConfig.DEFAULT_TREND_MIN_VALID_DAYS)
            int trendMinValidDays,
            @ConfigProperty(name = "coach.readiness.required-metrics")
            Optional<String> requiredMetrics) {
        String requiredConfig = requiredMetrics
                .filter(value -> !value.isBlank())
                .orElse(ReadinessConfig.DEFAULT_REQUIRED_METRICS);
        this.config = new ReadinessConfig(
                sleepWeight,
                hrvWeight,
                loadWeight,
                sleepTrendWeight,
                hrvTrendWeight,
                highThreshold,
                moderateThreshold,
                hardSessionPenalty,
                hardSessionDurationMinutes,
                hardSessionLoadThreshold,
                trendMinValidDays,
                MetricGroup.parseList(requiredConfig));
    }

    /**
     * Exposes the validated readiness formula configuration.
     *
     * @return readiness configuration
     */
    @Produces
    @Singleton
    public ReadinessConfig readinessConfig() {
        return config;
    }
}
