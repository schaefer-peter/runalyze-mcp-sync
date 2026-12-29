package dev.schaefer.runalyze.mcp.coach;

import dev.schaefer.runalyze.mcp.domain.ActivitySummary;
import dev.schaefer.runalyze.mcp.domain.HrvMetrics;
import dev.schaefer.runalyze.mcp.domain.Intensity;
import dev.schaefer.runalyze.mcp.domain.ReadinessLevel;
import dev.schaefer.runalyze.mcp.domain.SleepMetrics;
import dev.schaefer.runalyze.mcp.domain.Sport;
import dev.schaefer.runalyze.mcp.domain.TrainingLoadMetrics;
import dev.schaefer.runalyze.mcp.domain.TrainingMetrics;
import dev.schaefer.runalyze.mcp.domain.TrainingRecommendation;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RecommendationEngineTest {

    private static final LocalDate DAY = LocalDate.of(2026, 12, 29);

    private final RecommendationEngine engine = new RecommendationEngine();

    @Test
    void recommendsRecoveryWhenReadinessIsLow() {
        TrainingMetrics metrics = new TrainingMetrics(
                DAY,
                new SleepMetrics(DAY, 5.0, 35.0),
                new HrvMetrics(DAY, 45.0, 60.0),
                new TrainingLoadMetrics(DAY, 80.0, 100.0, -20.0, 1.6),
                List.of());

        TrainingRecommendation recommendation = engine.recommend(metrics);

        assertEquals(ReadinessLevel.LOW, recommendation.readiness());
        assertTrue(recommendation.readinessScore() < 55);
        assertTrue(recommendation.sessions().stream().anyMatch(s -> s.sport() == Sport.YOGA));
        assertTrue(recommendation.sessions().stream().noneMatch(s -> s.intensity() == Intensity.HARD));
        assertFalse(recommendation.rationale().isEmpty());
        assertNotNull(recommendation.generatedAt());
    }

    @Test
    void recommendsBalancedPlanForModerateReadiness() {
        TrainingMetrics metrics = new TrainingMetrics(
                DAY,
                new SleepMetrics(DAY, 7.0, 65.0),
                new HrvMetrics(DAY, 57.6, 60.0),
                new TrainingLoadMetrics(DAY, 70.0, 75.0, -5.0, 1.05),
                List.of());

        TrainingRecommendation recommendation = engine.recommend(metrics);

        assertEquals(ReadinessLevel.MODERATE, recommendation.readiness());
        assertTrue(recommendation.readinessScore() >= 55 && recommendation.readinessScore() < 80);
        assertTrue(recommendation.sessions().stream().anyMatch(s -> s.sport() == Sport.RUNNING));
        assertTrue(recommendation.sessions().stream().anyMatch(s -> s.sport() == Sport.KETTLEBELL));
        assertTrue(recommendation.sessions().stream().noneMatch(s -> s.intensity() == Intensity.HARD));
    }

    @Test
    void recommendsPerformancePlanForHighReadiness() {
        TrainingMetrics metrics = highReadinessMetrics(List.of());

        TrainingRecommendation recommendation = engine.recommend(metrics);

        assertEquals(ReadinessLevel.HIGH, recommendation.readiness());
        assertTrue(recommendation.readinessScore() >= 80);
        assertTrue(recommendation.sessions().stream()
                .anyMatch(s -> s.sport() == Sport.RUNNING && s.intensity() == Intensity.HARD));
        assertTrue(recommendation.sessions().stream().anyMatch(s -> s.sport() == Sport.KETTLEBELL));
    }

    @Test
    void fallsBackToConservativePlanWhenNoMetricsAreAvailable() {
        TrainingRecommendation recommendation = engine.recommend(TrainingMetrics.empty(DAY));

        assertEquals(ReadinessLevel.UNKNOWN, recommendation.readiness());
        assertEquals(50, recommendation.readinessScore());
        assertEquals(1, recommendation.rationale().size());
        assertTrue(recommendation.rationale().get(0).contains("No sleep, HRV or training load data"));
        assertEquals(3, recommendation.sessions().size());
        assertTrue(recommendation.sessions().stream().noneMatch(s -> s.intensity() == Intensity.HARD));
    }

    @Test
    void reducesScoreAfterHardSessionWithinLast24Hours() {
        TrainingRecommendation baseline = engine.recommend(highReadinessMetrics(List.of()));

        TrainingMetrics withHardSession = highReadinessMetrics(List.of(
                new ActivitySummary(1L, DAY.minusDays(1), "running", 120, 24.0, 140.0)));
        TrainingRecommendation penalized = engine.recommend(withHardSession);

        assertEquals(baseline.readinessScore() - 10, penalized.readinessScore());
        assertTrue(penalized.rationale().stream()
                .anyMatch(reason -> reason.contains("High training stimulus")));
    }

    private TrainingMetrics highReadinessMetrics(List<ActivitySummary> recentActivities) {
        return new TrainingMetrics(
                DAY,
                new SleepMetrics(DAY, 8.0, 90.0),
                new HrvMetrics(DAY, 70.0, 60.0),
                new TrainingLoadMetrics(DAY, 85.0, 77.0, 8.0, 0.95),
                recentActivities);
    }
}
