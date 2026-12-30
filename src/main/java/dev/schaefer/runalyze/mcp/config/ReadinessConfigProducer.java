package dev.schaefer.runalyze.mcp.config;

import dev.schaefer.runalyze.mcp.domain.MetricGroup;
import io.quarkus.runtime.Startup;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import org.eclipse.microprofile.config.inject.ConfigProperty;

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
            @ConfigProperty(name = "coach.readiness.weight.sleep", defaultValue = "0.30")
            double sleepWeight,
            @ConfigProperty(name = "coach.readiness.weight.hrv", defaultValue = "0.35")
            double hrvWeight,
            @ConfigProperty(name = "coach.readiness.weight.load", defaultValue = "0.35")
            double loadWeight,
            @ConfigProperty(name = "coach.readiness.weight.sleep-trend", defaultValue = "0.10")
            double sleepTrendWeight,
            @ConfigProperty(name = "coach.readiness.weight.hrv-trend", defaultValue = "0.10")
            double hrvTrendWeight,
            @ConfigProperty(name = "coach.readiness.threshold.high", defaultValue = "80")
            int highThreshold,
            @ConfigProperty(name = "coach.readiness.threshold.moderate", defaultValue = "55")
            int moderateThreshold,
            @ConfigProperty(name = "coach.readiness.hard-session.penalty", defaultValue = "10")
            double hardSessionPenalty,
            @ConfigProperty(name = "coach.readiness.hard-session.duration-minutes", defaultValue = "90")
            int hardSessionDurationMinutes,
            @ConfigProperty(name = "coach.readiness.hard-session.load", defaultValue = "100")
            double hardSessionLoadThreshold,
            @ConfigProperty(name = "coach.readiness.trend.min-valid-days", defaultValue = "4")
            int trendMinValidDays,
            @ConfigProperty(name = "coach.readiness.required-metrics", defaultValue = "sleep,hrv")
            String requiredMetrics) {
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
                MetricGroup.parseList(requiredMetrics));
    }

    @Produces
    @Singleton
    public ReadinessConfig readinessConfig() {
        return config;
    }
}
