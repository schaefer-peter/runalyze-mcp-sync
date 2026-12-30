package dev.schaefer.runalyze.mcp.coach;

import dev.schaefer.runalyze.mcp.config.ReadinessConfig;
import dev.schaefer.runalyze.mcp.domain.ActivitySummary;
import dev.schaefer.runalyze.mcp.domain.HrvMetrics;
import dev.schaefer.runalyze.mcp.domain.Intensity;
import dev.schaefer.runalyze.mcp.domain.MetricGroup;
import dev.schaefer.runalyze.mcp.domain.ReadinessComponent;
import dev.schaefer.runalyze.mcp.domain.ReadinessComponentType;
import dev.schaefer.runalyze.mcp.domain.ReadinessLevel;
import dev.schaefer.runalyze.mcp.domain.ReadinessSource;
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
import static org.junit.jupiter.api.Assertions.assertThrows;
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
        RecommendationEngine withoutRequiredGroups = new RecommendationEngine(config(
                0.30, 0.35, 0.35, 0.10, 0.10, 80, 55, 10.0, 90, 100.0, 4, List.of()));

        TrainingRecommendation recommendation = withoutRequiredGroups.recommend(TrainingMetrics.empty(DAY));

        assertEquals(ReadinessLevel.UNKNOWN, recommendation.readiness());
        assertEquals(ReadinessSource.APP_FORMULA, recommendation.readinessSource());
        assertEquals(50, recommendation.readinessScore());
        assertEquals(List.of(MetricGroup.SLEEP, MetricGroup.HRV, MetricGroup.TRAINING_LOAD,
                MetricGroup.ACTIVITIES), recommendation.missingMetrics());
        assertEquals(1, recommendation.rationale().size());
        assertTrue(recommendation.rationale().get(0).contains("No sleep, HRV or training load data"));
        assertEquals(3, recommendation.sessions().size());
        assertTrue(recommendation.sessions().stream().noneMatch(s -> s.intensity() == Intensity.HARD));
    }

    @Test
    void preventsPublicationWhenRequiredMetricGroupsAreMissing() {
        TrainingMetrics withoutSleepOrHrv = new TrainingMetrics(
                DAY,
                null,
                null,
                new TrainingLoadMetrics(DAY, 62.0, 57.0, 5.0, 1.05),
                List.of(new ActivitySummary(1L, DAY.minusDays(1), "running", 30, 5.0, null)));

        MissingRequiredMetricsException exception = assertThrows(
                MissingRequiredMetricsException.class,
                () -> engine.recommend(withoutSleepOrHrv));

        assertEquals(List.of(MetricGroup.SLEEP, MetricGroup.HRV), exception.missingMetrics());
    }

    @Test
    void usesConfiguredRequiredMetricGroups() {
        RecommendationEngine sleepOnlyRequired = new RecommendationEngine(config(
                0.30, 0.35, 0.35, 0.10, 0.10, 80, 55, 10.0, 90, 100.0, 4,
                List.of(MetricGroup.SLEEP)));
        TrainingMetrics sleepOnly = new TrainingMetrics(
                DAY,
                new SleepMetrics(DAY, 8.0, 90.0),
                null,
                null,
                List.of());

        TrainingRecommendation recommendation = sleepOnlyRequired.recommend(sleepOnly);

        assertEquals(95, recommendation.readinessScore());
        assertEquals(List.of(MetricGroup.HRV, MetricGroup.TRAINING_LOAD, MetricGroup.ACTIVITIES),
                recommendation.missingMetrics());

        RecommendationEngine activitiesRequired = new RecommendationEngine(config(
                0.30, 0.35, 0.35, 0.10, 0.10, 80, 55, 10.0, 90, 100.0, 4,
                List.of(MetricGroup.ACTIVITIES)));
        MissingRequiredMetricsException exception = assertThrows(
                MissingRequiredMetricsException.class,
                () -> activitiesRequired.recommend(highReadinessMetrics(List.of())));
        assertEquals(List.of(MetricGroup.ACTIVITIES), exception.missingMetrics());
    }

    @Test
    void exposesReadinessComponentsAndSourceForCompleteMetrics() {
        TrainingRecommendation recommendation = engine.recommend(highReadinessMetrics(List.of(
                new ActivitySummary(1L, DAY.minusDays(1), "running", 30, 5.0, null))));

        assertEquals(ReadinessSource.APP_FORMULA, recommendation.readinessSource());
        assertTrue(recommendation.missingMetrics().isEmpty());
        assertEquals(3, recommendation.components().size());

        ReadinessComponent sleep = component(recommendation, ReadinessComponentType.SLEEP);
        assertEquals(95.0, sleep.score(), 0.0001);
        assertEquals(0.30, sleep.configuredWeight(), 0.0001);
        assertEquals(0.30, sleep.effectiveWeight(), 0.0001);
        assertTrue(sleep.assessment().contains("Sleep"));

        ReadinessComponent hrv = component(recommendation, ReadinessComponentType.HRV);
        assertEquals(100.0, hrv.score(), 0.0001);
        assertEquals(0.35, hrv.configuredWeight(), 0.0001);
        assertEquals(0.35, hrv.effectiveWeight(), 0.0001);
        assertTrue(hrv.assessment().contains("rMSSD"));

        ReadinessComponent load = component(recommendation, ReadinessComponentType.TRAINING_LOAD);
        assertEquals(92.5, load.score(), 0.0001);
        assertEquals(0.35, load.configuredWeight(), 0.0001);
        assertEquals(0.35, load.effectiveWeight(), 0.0001);
        assertTrue(load.assessment().contains("TSB"));
    }

    @Test
    void renormalisesOverAvailableComponentsAndReportsMissingOptionalGroups() {
        TrainingMetrics metrics = new TrainingMetrics(
                DAY,
                new SleepMetrics(DAY, 8.0, 90.0),
                new HrvMetrics(DAY, 70.0, 60.0),
                null,
                List.of());

        TrainingRecommendation recommendation = engine.recommend(metrics);

        assertEquals(List.of(MetricGroup.TRAINING_LOAD, MetricGroup.ACTIVITIES),
                recommendation.missingMetrics());
        assertEquals(2, recommendation.components().size());

        ReadinessComponent sleep = component(recommendation, ReadinessComponentType.SLEEP);
        ReadinessComponent hrv = component(recommendation, ReadinessComponentType.HRV);
        assertEquals(0.30 / 0.65, sleep.effectiveWeight(), 0.0001);
        assertEquals(0.35 / 0.65, hrv.effectiveWeight(), 0.0001);
        assertEquals(1.0, sleep.effectiveWeight() + hrv.effectiveWeight(), 0.0001);
        assertEquals(98, recommendation.readinessScore());
        assertTrue(recommendation.rationale().stream()
                .anyMatch(reason -> reason.contains("Missing optional metric groups")));
    }

    @Test
    void prefersRunalyzeReadinessWhenProvidedAndIdentifiesItsSource() {
        TrainingMetrics metrics = new TrainingMetrics(
                DAY,
                new SleepMetrics(DAY, 8.0, 90.0),
                new HrvMetrics(DAY, 70.0, 60.0),
                new TrainingLoadMetrics(DAY, 85.0, 77.0, 8.0, 0.95),
                List.of(new ActivitySummary(1L, DAY.minusDays(1), "running", 120, 24.0, 140.0)),
                88.0);

        TrainingRecommendation recommendation = engine.recommend(metrics);

        assertEquals(ReadinessSource.RUNALYZE, recommendation.readinessSource());
        assertEquals(88, recommendation.readinessScore());
        assertEquals(ReadinessLevel.HIGH, recommendation.readiness());
        assertTrue(recommendation.components().isEmpty());
        assertTrue(recommendation.missingMetrics().isEmpty());
        assertTrue(recommendation.rationale().stream()
                .anyMatch(reason -> reason.contains("provided by Runalyze")));
    }

    @Test
    void appliesConfiguredThresholdsToRunalyzeReadiness() {
        RecommendationEngine configured = new RecommendationEngine(config(
                0.30, 0.35, 0.35, 0.10, 0.10, 90, 85, 10.0, 90, 100.0, 4,
                List.of(MetricGroup.SLEEP, MetricGroup.HRV)));
        TrainingMetrics metrics = new TrainingMetrics(
                DAY,
                new SleepMetrics(DAY, 8.0, 90.0),
                new HrvMetrics(DAY, 70.0, 60.0),
                null,
                List.of(new ActivitySummary(1L, DAY.minusDays(1), "running", 30, 5.0, null)),
                88.0);

        TrainingRecommendation recommendation = configured.recommend(metrics);

        assertEquals(ReadinessSource.RUNALYZE, recommendation.readinessSource());
        assertEquals(ReadinessLevel.MODERATE, recommendation.readiness());
    }

    @Test
    void appliesConfiguredComponentWeights() {
        RecommendationEngine configured = new RecommendationEngine(config(
                1.0, 0.0, 0.0, 0.0, 0.0, 80, 55, 10.0, 90, 100.0, 4,
                List.of(MetricGroup.SLEEP, MetricGroup.HRV)));

        TrainingRecommendation recommendation = configured.recommend(highReadinessMetrics(List.of(
                new ActivitySummary(1L, DAY.minusDays(1), "running", 30, 5.0, null))));

        assertEquals(95, recommendation.readinessScore());
        assertEquals(1.0, component(recommendation, ReadinessComponentType.SLEEP).effectiveWeight(), 0.0001);
        assertEquals(0.0, component(recommendation, ReadinessComponentType.HRV).effectiveWeight(), 0.0001);
        assertEquals(0.0, component(recommendation, ReadinessComponentType.TRAINING_LOAD).effectiveWeight(), 0.0001);
    }

    @Test
    void appliesConfiguredReadinessThresholds() {
        RecommendationEngine configured = new RecommendationEngine(config(
                0.30, 0.35, 0.35, 0.10, 0.10, 99, 98, 10.0, 90, 100.0, 4,
                List.of(MetricGroup.SLEEP, MetricGroup.HRV)));

        TrainingRecommendation recommendation = configured.recommend(highReadinessMetrics(List.of(
                new ActivitySummary(1L, DAY.minusDays(1), "running", 30, 5.0, null))));

        assertEquals(ReadinessLevel.LOW, recommendation.readiness());
    }

    @Test
    void appliesConfiguredHardSessionThresholdsAndPenalty() {
        RecommendationEngine configured = new RecommendationEngine(config(
                0.30, 0.35, 0.35, 0.10, 0.10, 80, 55, 25.0, 60, 80.0, 4,
                List.of(MetricGroup.SLEEP, MetricGroup.HRV)));

        TrainingRecommendation baseline = configured.recommend(highReadinessMetrics(List.of(
                new ActivitySummary(1L, DAY.minusDays(1), "running", 59, 12.0, 79.0))));
        TrainingRecommendation penalized = configured.recommend(highReadinessMetrics(List.of(
                new ActivitySummary(1L, DAY.minusDays(1), "running", 60, 12.0, 79.0))));

        assertEquals(25, baseline.readinessScore() - penalized.readinessScore());
        assertTrue(penalized.rationale().stream()
                .anyMatch(reason -> reason.contains("High training stimulus")));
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

    private ReadinessComponent component(
            TrainingRecommendation recommendation, ReadinessComponentType type) {
        return recommendation.components().stream()
                .filter(component -> component.component() == type)
                .findFirst()
                .orElseThrow();
    }

    private ReadinessConfig config(
            double sleepWeight,
            double hrvWeight,
            double loadWeight,
            double sleepTrendWeight,
            double hrvTrendWeight,
            int highThreshold,
            int moderateThreshold,
            double penalty,
            int hardDurationMinutes,
            double hardLoadThreshold,
            int trendMinValidDays,
            List<MetricGroup> requiredMetrics) {
        return new ReadinessConfig(
                sleepWeight,
                hrvWeight,
                loadWeight,
                sleepTrendWeight,
                hrvTrendWeight,
                highThreshold,
                moderateThreshold,
                penalty,
                hardDurationMinutes,
                hardLoadThreshold,
                trendMinValidDays,
                requiredMetrics);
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
