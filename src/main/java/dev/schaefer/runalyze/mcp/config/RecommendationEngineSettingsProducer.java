package dev.schaefer.runalyze.mcp.config;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;

import java.time.Clock;

/**
 * Combines validated coach configuration beans into the recommendation engine settings.
 */
@ApplicationScoped
public class RecommendationEngineSettingsProducer {

    private final RecommendationEngineSettings settings;

    @Inject
    public RecommendationEngineSettingsProducer(
            ReadinessConfig readinessConfig,
            WeeklyRhythm weeklyRhythm,
            DoseAdjustmentConfig doseAdjustmentConfig,
            Clock clock,
            CoachLanguage language) {
        this.settings = new RecommendationEngineSettings(
                readinessConfig, weeklyRhythm, doseAdjustmentConfig, clock, language);
    }

    /**
     * Exposes the combined recommendation engine settings.
     *
     * @return engine settings
     */
    @Produces
    @Singleton
    public RecommendationEngineSettings recommendationEngineSettings() {
        return settings;
    }
}
