package dev.schaefer.runalyze.mcp.coach;

import dev.schaefer.runalyze.mcp.config.CoachLanguage;
import dev.schaefer.runalyze.mcp.config.DoseAdjustmentConfig;
import dev.schaefer.runalyze.mcp.config.ReadinessConfig;
import dev.schaefer.runalyze.mcp.config.RecommendationEngineSettings;
import dev.schaefer.runalyze.mcp.config.WeeklyRhythm;

import java.time.Clock;

final class TestEngines {

    private TestEngines() {
    }

    static RecommendationEngine engine() {
        return new RecommendationEngine();
    }

    static RecommendationEngine engine(ReadinessConfig config) {
        return new RecommendationEngine(
                RecommendationEngineSettings.builder().readinessConfig(config).build());
    }

    static RecommendationEngine engine(ReadinessConfig config, CoachLanguage language) {
        return new RecommendationEngine(RecommendationEngineSettings.builder()
                .readinessConfig(config)
                .language(language)
                .build());
    }

    static RecommendationEngine engine(ReadinessConfig config, WeeklyRhythm rhythm) {
        return new RecommendationEngine(RecommendationEngineSettings.builder()
                .readinessConfig(config)
                .weeklyRhythm(rhythm)
                .build());
    }

    static RecommendationEngine engine(
            ReadinessConfig config, WeeklyRhythm rhythm, CoachLanguage language) {
        return new RecommendationEngine(RecommendationEngineSettings.builder()
                .readinessConfig(config)
                .weeklyRhythm(rhythm)
                .language(language)
                .build());
    }

    static RecommendationEngine engine(
            ReadinessConfig config,
            WeeklyRhythm rhythm,
            DoseAdjustmentConfig doseAdjustment,
            CoachLanguage language) {
        return new RecommendationEngine(RecommendationEngineSettings.builder()
                .readinessConfig(config)
                .weeklyRhythm(rhythm)
                .doseAdjustmentConfig(doseAdjustment)
                .language(language)
                .build());
    }

    static RecommendationEngine engine(
            ReadinessConfig config,
            WeeklyRhythm rhythm,
            DoseAdjustmentConfig doseAdjustment,
            Clock clock) {
        return new RecommendationEngine(RecommendationEngineSettings.builder()
                .readinessConfig(config)
                .weeklyRhythm(rhythm)
                .doseAdjustmentConfig(doseAdjustment)
                .clock(clock)
                .build());
    }

    static RecommendationEngine engine(
            ReadinessConfig config,
            WeeklyRhythm rhythm,
            DoseAdjustmentConfig doseAdjustment,
            Clock clock,
            CoachLanguage language) {
        return new RecommendationEngine(RecommendationEngineSettings.builder()
                .readinessConfig(config)
                .weeklyRhythm(rhythm)
                .doseAdjustmentConfig(doseAdjustment)
                .clock(clock)
                .language(language)
                .build());
    }
}
