package dev.schaefer.runalyze.mcp.coach;

import dev.schaefer.runalyze.mcp.config.CoachLanguage;
import dev.schaefer.runalyze.mcp.config.ReadinessConfig;
import dev.schaefer.runalyze.mcp.domain.ActivitySummary;
import dev.schaefer.runalyze.mcp.domain.HealthIssue;
import dev.schaefer.runalyze.mcp.domain.HrvHistory;
import dev.schaefer.runalyze.mcp.domain.HrvMetrics;
import dev.schaefer.runalyze.mcp.domain.Intensity;
import dev.schaefer.runalyze.mcp.domain.MetricGroup;
import dev.schaefer.runalyze.mcp.domain.ReadinessComponent;
import dev.schaefer.runalyze.mcp.domain.ReadinessComponentType;
import dev.schaefer.runalyze.mcp.domain.ReadinessLevel;
import dev.schaefer.runalyze.mcp.domain.ReadinessSource;
import dev.schaefer.runalyze.mcp.domain.ScheduleExceptionEntry;
import dev.schaefer.runalyze.mcp.domain.SleepHistory;
import dev.schaefer.runalyze.mcp.domain.SleepMetrics;
import dev.schaefer.runalyze.mcp.domain.Sport;
import dev.schaefer.runalyze.mcp.domain.TrainingLoadMetrics;
import dev.schaefer.runalyze.mcp.domain.TrainingMetrics;
import dev.schaefer.runalyze.mcp.domain.TrainingRecommendation;
import dev.schaefer.runalyze.mcp.domain.TrendAssessment;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RecommendationEngineTest {

    private static final LocalDate DAY = LocalDate.of(2026, 12, 29);

    private final RecommendationEngine engine =
            TestEngines.engine(ReadinessConfig.defaults(), CoachLanguage.ENGLISH);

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
        assertFalse(recommendation.restDay());
        assertEquals(Sport.RUNNING, recommendation.primarySession().sport());
        assertEquals(Intensity.RECOVERY, recommendation.primarySession().dose().intensity());
        assertTrue(recommendation.optionalSessions().isEmpty());
        assertFalse(recommendation.rationale().isEmpty());
        assertNotNull(recommendation.generatedAt());
    }

    @Test
    void selectsConfiguredPrimarySessionForModerateReadiness() {
        TrainingMetrics metrics = new TrainingMetrics(
                DAY,
                new SleepMetrics(DAY, 7.0, 65.0),
                new HrvMetrics(DAY, 57.6, 60.0),
                new TrainingLoadMetrics(DAY, 70.0, 75.0, -5.0, 1.05),
                List.of());

        TrainingRecommendation recommendation = engine.recommend(metrics);

        assertEquals(ReadinessLevel.MODERATE, recommendation.readiness());
        assertTrue(recommendation.readinessScore() >= 55 && recommendation.readinessScore() < 80);
        assertFalse(recommendation.restDay());
        assertEquals(Sport.RUNNING, recommendation.primarySession().sport());
        assertTrue(recommendation.primarySession().dose().intensity() != Intensity.HARD);
        assertTrue(recommendation.optionalSessions().isEmpty());
    }

    @Test
    void highReadinessDoesNotExceedBaselineSession() {
        TrainingMetrics metrics = highReadinessMetrics(List.of());

        TrainingRecommendation recommendation = engine.recommend(metrics);

        assertEquals(ReadinessLevel.HIGH, recommendation.readiness());
        assertTrue(recommendation.readinessScore() >= 80);
        assertFalse(recommendation.restDay());
        assertEquals(Sport.RUNNING, recommendation.primarySession().sport());
        assertTrue(recommendation.primarySession().dose().intensity() != Intensity.HARD);
        assertTrue(recommendation.optionalSessions().isEmpty());
    }

    @Test
    void forcesRestDayWhenHealthIssueIsActiveAndOverridesScheduleExceptions() {
        List<HealthIssue> healthIssues = List.of(
                new HealthIssue(
                        42L,
                        "illness",
                        "Krankheit",
                        "Erkältung",
                        "Ganzkörper",
                        "Grippe",
                        LocalDate.of(2026, 12, 20),
                        null,
                        true),
                new HealthIssue(
                        41L,
                        "injury",
                        "Verletzung",
                        "Fußverletzung",
                        "Fuß",
                        null,
                        LocalDate.of(2026, 12, 25),
                        null,
                        true));
        TrainingMetrics metrics = new TrainingMetrics(
                DAY,
                new SleepMetrics(DAY, 8.0, 90.0),
                new HrvMetrics(DAY, 70.0, 60.0),
                new TrainingLoadMetrics(DAY, 85.0, 77.0, 8.0, 0.95),
                List.of(),
                null,
                null,
                null,
                healthIssues);

        TrainingRecommendation recommendation = engine.recommend(
                metrics, List.of(ScheduleExceptionEntry.substitute(DAY, Sport.BODYWEIGHT)));

        assertEquals(ReadinessLevel.HIGH, recommendation.readiness());
        assertTrue(recommendation.restDay());
        assertNull(recommendation.primarySession());
        assertNull(recommendation.omittedSession());
        assertNull(recommendation.scheduleDeviation());
        assertEquals(healthIssues, recommendation.activeHealthIssues());
        assertTrue(recommendation.summary().contains("Active health issue"));
        assertTrue(recommendation.rationale().stream()
                .anyMatch(line -> line.contains("Krankheit")
                        && line.contains("Erkältung")
                        && line.contains("since 2026-12-20")));
        assertTrue(recommendation.rationale().stream()
                .anyMatch(line -> line.contains("Verletzung") && line.contains("Fußverletzung")));
        assertEquals(1, recommendation.rationale().stream()
                .filter(line -> line.contains("no training today"))
                .count());
    }

    @Test
    void healthRestDayDoesNotRequireMissingTrainingMetrics() {
        TrainingMetrics metrics = new TrainingMetrics(
                DAY,
                null,
                null,
                null,
                List.of(),
                null,
                null,
                null,
                List.of(new HealthIssue(
                        42L,
                        "illness",
                        null,
                        "Erkältung",
                        null,
                        null,
                        LocalDate.of(2026, 12, 20),
                        null,
                        true)));

        TrainingRecommendation recommendation = engine.recommend(metrics);

        assertEquals(ReadinessLevel.UNKNOWN, recommendation.readiness());
        assertTrue(recommendation.restDay());
        assertNull(recommendation.primarySession());
        assertTrue(recommendation.rationale().stream()
                .anyMatch(line -> line.contains("illness")
                        && line.contains("Erkältung")
                        && line.contains("since 2026-12-20")));
    }

    @Test
    void listsClosedHealthIssuePeriodInRationale() {
        TrainingMetrics metrics = new TrainingMetrics(
                DAY,
                new SleepMetrics(DAY, 8.0, 90.0),
                new HrvMetrics(DAY, 70.0, 60.0),
                new TrainingLoadMetrics(DAY, 85.0, 77.0, 8.0, 0.95),
                List.of(),
                null,
                null,
                null,
                List.of(new HealthIssue(
                        41L,
                        "injury",
                        "Verletzung",
                        "Fußverletzung",
                        "Fuß",
                        null,
                        LocalDate.of(2026, 12, 25),
                        LocalDate.of(2026, 12, 31),
                        true)));

        TrainingRecommendation recommendation = engine.recommend(metrics);

        assertTrue(recommendation.restDay());
        assertTrue(recommendation.rationale().stream()
                .anyMatch(line -> line.contains("Verletzung")
                        && line.contains("Fußverletzung")
                        && line.contains("2026-12-25 to 2026-12-31")));
    }

    @Test
    void fallsBackToConservativePlanWhenNoMetricsAreAvailable() {
        RecommendationEngine withoutRequiredGroups = englishEngine(config(
                0.30, 0.35, 0.35, 0.10, 0.10, 80, 55, 10.0, 90, 100.0, 4, List.of()));

        TrainingRecommendation recommendation = withoutRequiredGroups.recommend(TrainingMetrics.empty(DAY));

        assertEquals(ReadinessLevel.UNKNOWN, recommendation.readiness());
        assertEquals(ReadinessSource.APP_FORMULA, recommendation.readinessSource());
        assertEquals(50, recommendation.readinessScore());
        assertEquals(List.of(MetricGroup.SLEEP, MetricGroup.HRV, MetricGroup.TRAINING_LOAD,
                MetricGroup.ACTIVITIES), recommendation.missingMetrics());
        assertEquals(7, recommendation.rationale().size());
        assertTrue(recommendation.rationale().get(0).contains("No sleep, HRV or training load data"));
        assertTrue(recommendation.rationale().stream()
                .anyMatch(reason -> reason.contains("not medical advice")));
        assertTrue(recommendation.rationale().stream()
                .anyMatch(reason -> reason.contains("Sleep trend unavailable")));
        assertTrue(recommendation.rationale().stream()
                .anyMatch(reason -> reason.contains("HRV trend unavailable")));
        assertFalse(recommendation.restDay());
        assertEquals(Sport.RUNNING, recommendation.primarySession().sport());
        assertTrue(recommendation.primarySession().dose().intensity() != Intensity.HARD);
        assertTrue(recommendation.optionalSessions().isEmpty());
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
        RecommendationEngine sleepOnlyRequired = englishEngine(config(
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

        RecommendationEngine activitiesRequired = englishEngine(config(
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
    void includesSleepAndHrvTrendsAsSeparateWeightedComponentsWithRationale() {
        TrainingMetrics metrics = metricsWithTrends(
                sleepHistory(DAY, List.of(
                        new SleepMetrics(DAY.minusDays(7), 8.0, 90.0),
                        new SleepMetrics(DAY.minusDays(6), 8.0, 90.0),
                        new SleepMetrics(DAY.minusDays(5), 8.0, 90.0),
                        new SleepMetrics(DAY.minusDays(4), 8.0, 90.0),
                        new SleepMetrics(DAY.minusDays(3), 8.0, 90.0))),
                60.0,
                hrvHistory(DAY, 60.0, List.of(
                        new HrvMetrics(DAY.minusDays(7), 66.0, null),
                        new HrvMetrics(DAY.minusDays(6), 66.0, null),
                        new HrvMetrics(DAY.minusDays(5), 66.0, null),
                        new HrvMetrics(DAY.minusDays(4), 66.0, null),
                        new HrvMetrics(DAY.minusDays(3), 66.0, null))),
                List.of(new ActivitySummary(1L, DAY.minusDays(1), "running", 30, 5.0, null)));

        TrainingRecommendation recommendation = engine.recommend(metrics);

        assertEquals(5, recommendation.components().size());
        ReadinessComponent sleepTrend = component(recommendation, ReadinessComponentType.SLEEP_TREND);
        assertEquals(95.0, sleepTrend.score(), 0.0001);
        assertEquals(0.10, sleepTrend.configuredWeight(), 0.0001);
        assertEquals(0.10 / 1.20, sleepTrend.effectiveWeight(), 0.0001);
        assertTrue(sleepTrend.assessment().contains("Seven-day sleep trend"));
        assertTrue(sleepTrend.assessment().contains("5/7"));

        ReadinessComponent hrvTrend = component(recommendation, ReadinessComponentType.HRV_TREND);
        assertEquals(100.0, hrvTrend.score(), 0.0001);
        assertEquals(0.10, hrvTrend.configuredWeight(), 0.0001);
        assertEquals(0.10 / 1.20, hrvTrend.effectiveWeight(), 0.0001);
        assertTrue(hrvTrend.assessment().contains("Seven-day HRV trend"));
        assertTrue(hrvTrend.assessment().contains("5/7"));

        assertTrue(recommendation.rationale().stream()
                .anyMatch(reason -> reason.contains("Seven-day sleep trend")));
        assertTrue(recommendation.rationale().stream()
                .anyMatch(reason -> reason.contains("Seven-day HRV trend")));

        TrendAssessment sleepAssessment = trend(recommendation, ReadinessComponentType.SLEEP_TREND);
        assertTrue(sleepAssessment.available());
        assertEquals(5, sleepAssessment.validDays());
        assertEquals(7, sleepAssessment.windowDays());
        assertEquals(4, sleepAssessment.minValidDays());
        TrendAssessment hrvAssessment = trend(recommendation, ReadinessComponentType.HRV_TREND);
        assertTrue(hrvAssessment.available());
        assertEquals(5, hrvAssessment.validDays());
        assertEquals(7, hrvAssessment.windowDays());
        assertEquals(4, hrvAssessment.minValidDays());
    }

    @Test
    void requiresConfiguredMinimumValidTrendDaysAndReportsInsufficientCoverage() {
        RecommendationEngine configured = englishEngine(config(
                0.30, 0.35, 0.35, 0.10, 0.10, 80, 55, 10.0, 90, 100.0, 4,
                List.of(MetricGroup.SLEEP, MetricGroup.HRV)));
        TrainingMetrics metrics = metricsWithTrends(
                sleepHistory(DAY, List.of(
                        new SleepMetrics(DAY.minusDays(7), 8.0, 90.0),
                        new SleepMetrics(DAY.minusDays(6), 8.0, 90.0),
                        new SleepMetrics(DAY.minusDays(5), 8.0, 90.0))),
                60.0,
                hrvHistory(DAY, 60.0, List.of(
                        new HrvMetrics(DAY.minusDays(7), 66.0, null),
                        new HrvMetrics(DAY.minusDays(6), 66.0, null),
                        new HrvMetrics(DAY.minusDays(5), 66.0, null))),
                List.of(new ActivitySummary(1L, DAY.minusDays(1), "running", 30, 5.0, null)));

        TrainingRecommendation recommendation = configured.recommend(metrics);

        assertEquals(3, recommendation.components().size());
        assertTrue(recommendation.components().stream()
                .noneMatch(component -> component.component() == ReadinessComponentType.SLEEP_TREND));
        assertTrue(recommendation.components().stream()
                .noneMatch(component -> component.component() == ReadinessComponentType.HRV_TREND));
        TrendAssessment sleepAssessment = trend(recommendation, ReadinessComponentType.SLEEP_TREND);
        assertFalse(sleepAssessment.available());
        assertEquals(3, sleepAssessment.validDays());
        assertEquals(4, sleepAssessment.minValidDays());
        assertTrue(sleepAssessment.explanation().contains("3 of 7"));
        assertTrue(sleepAssessment.explanation().contains("minimum 4"));
        assertTrue(recommendation.rationale().stream()
                .anyMatch(reason -> reason.contains("Sleep trend unavailable")
                        && reason.contains("3 of 7") && reason.contains("minimum 4")));
        assertTrue(recommendation.rationale().stream()
                .anyMatch(reason -> reason.contains("HRV trend unavailable")));

        RecommendationEngine fourRequired = englishEngine(config(
                0.30, 0.35, 0.35, 0.10, 0.10, 80, 55, 10.0, 90, 100.0, 4,
                List.of(MetricGroup.SLEEP, MetricGroup.HRV)));
        TrainingMetrics fourNights = metricsWithTrends(
                sleepHistory(DAY, List.of(
                        new SleepMetrics(DAY.minusDays(7), 8.0, 90.0),
                        new SleepMetrics(DAY.minusDays(6), 8.0, 90.0),
                        new SleepMetrics(DAY.minusDays(5), 8.0, 90.0),
                        new SleepMetrics(DAY.minusDays(4), 8.0, 90.0))),
                60.0,
                hrvHistory(DAY, 60.0, List.of()),
                List.of(new ActivitySummary(1L, DAY.minusDays(1), "running", 30, 5.0, null)));
        TrainingRecommendation available = fourRequired.recommend(fourNights);
        assertTrue(trend(available, ReadinessComponentType.SLEEP_TREND).available());
        assertNotNull(component(available, ReadinessComponentType.SLEEP_TREND));
    }

    @Test
    void excludesMissingDaysAndOutOfWindowDaysFromTrendAverages() {
        List<SleepMetrics> nights = new ArrayList<>();
        nights.add(new SleepMetrics(DAY.minusDays(8), 8.0, 90.0));
        nights.add(new SleepMetrics(DAY.minusDays(7), 5.0, 35.0));
        nights.add(new SleepMetrics(DAY.minusDays(6), 5.0, 35.0));
        nights.add(new SleepMetrics(DAY.minusDays(5), 8.0, 90.0));
        nights.add(new SleepMetrics(DAY.minusDays(4), 8.0, 90.0));
        nights.add(new SleepMetrics(DAY, 8.0, 90.0));

        RecommendationEngine sleepTrendOnly = englishEngine(config(
                0.0, 0.0, 0.0, 1.0, 0.0, 80, 55, 10.0, 90, 100.0, 4,
                List.of(MetricGroup.SLEEP, MetricGroup.HRV)));
        TrainingMetrics metrics = metricsWithTrends(
                new SleepHistory(DAY.minusDays(7), DAY.minusDays(1), nights),
                60.0,
                hrvHistory(DAY, 60.0, List.of()),
                List.of(new ActivitySummary(1L, DAY.minusDays(1), "running", 30, 5.0, null)));

        TrainingRecommendation recommendation = sleepTrendOnly.recommend(metrics);

        ReadinessComponent sleepTrend = component(recommendation, ReadinessComponentType.SLEEP_TREND);
        assertEquals(4, trend(recommendation, ReadinessComponentType.SLEEP_TREND).validDays());
        assertEquals(66.25, sleepTrend.score(), 0.0001);
        assertEquals(1.0, sleepTrend.effectiveWeight(), 0.0001);
        assertEquals(66, recommendation.readinessScore());
    }

    @Test
    void appliesConfiguredTrendWeights() {
        RecommendationEngine configured = englishEngine(config(
                0.0, 0.0, 0.0, 0.75, 0.25, 80, 55, 10.0, 90, 100.0, 4,
                List.of(MetricGroup.SLEEP, MetricGroup.HRV)));
        TrainingMetrics metrics = metricsWithTrends(
                sleepHistory(DAY, List.of(
                        new SleepMetrics(DAY.minusDays(7), 8.0, 90.0),
                        new SleepMetrics(DAY.minusDays(6), 8.0, 90.0),
                        new SleepMetrics(DAY.minusDays(5), 8.0, 90.0),
                        new SleepMetrics(DAY.minusDays(4), 8.0, 90.0))),
                60.0,
                hrvHistory(DAY, 60.0, List.of(
                        new HrvMetrics(DAY.minusDays(7), 54.0, null),
                        new HrvMetrics(DAY.minusDays(6), 54.0, null),
                        new HrvMetrics(DAY.minusDays(5), 54.0, null),
                        new HrvMetrics(DAY.minusDays(4), 54.0, null))),
                List.of(new ActivitySummary(1L, DAY.minusDays(1), "running", 30, 5.0, null)));

        TrainingRecommendation recommendation = configured.recommend(metrics);

        ReadinessComponent sleepTrend = component(recommendation, ReadinessComponentType.SLEEP_TREND);
        assertEquals(0.75, sleepTrend.configuredWeight(), 0.0001);
        assertEquals(0.75, sleepTrend.effectiveWeight(), 0.0001);
        ReadinessComponent hrvTrend = component(recommendation, ReadinessComponentType.HRV_TREND);
        assertEquals(0.25, hrvTrend.configuredWeight(), 0.0001);
        assertEquals(0.25, hrvTrend.effectiveWeight(), 0.0001);
        // Sleep trend score 95, HRV trend ratio 54/60 = 0.90 => score 55.
        assertEquals(85, recommendation.readinessScore());
    }

    @Test
    void reportsTrendUnavailabilityWithoutBlockingRecommendation() {
        TrainingRecommendation recommendation = engine.recommend(highReadinessMetrics(List.of(
                new ActivitySummary(1L, DAY.minusDays(1), "running", 30, 5.0, null))));

        assertEquals(3, recommendation.components().size());
        assertFalse(trend(recommendation, ReadinessComponentType.SLEEP_TREND).available());
        assertEquals(0, trend(recommendation, ReadinessComponentType.SLEEP_TREND).validDays());
        assertTrue(recommendation.rationale().stream()
                .anyMatch(reason -> reason.contains("Sleep trend unavailable")));
        assertTrue(recommendation.rationale().stream()
                .anyMatch(reason -> reason.contains("HRV trend unavailable")));
        assertEquals(ReadinessLevel.HIGH, recommendation.readiness());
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
        assertEquals(3, recommendation.components().size());
        assertEquals(ReadinessComponentType.SLEEP, recommendation.components().get(0).component());
        assertEquals(ReadinessComponentType.HRV, recommendation.components().get(1).component());
        assertEquals(ReadinessComponentType.TRAINING_LOAD, recommendation.components().get(2).component());
        assertTrue(recommendation.missingMetrics().isEmpty());
        assertTrue(recommendation.rationale().stream()
                .anyMatch(reason -> reason.contains("Sleep:")));
        assertTrue(recommendation.rationale().stream()
                .anyMatch(reason -> reason.contains("rMSSD")));
        assertTrue(recommendation.rationale().stream()
                .anyMatch(reason -> reason.contains("provided by Runalyze")));
        assertTrue(recommendation.rationale().stream()
                .anyMatch(reason -> reason.contains("High training stimulus")));
        assertTrue(recommendation.rationale().stream()
                .anyMatch(reason -> reason.contains("Sleep trend unavailable")));
    }

    @Test
    void appliesConfiguredThresholdsToRunalyzeReadiness() {
        RecommendationEngine configured = englishEngine(config(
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
        RecommendationEngine configured = englishEngine(config(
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
        RecommendationEngine configured = englishEngine(config(
                0.30, 0.35, 0.35, 0.10, 0.10, 99, 98, 10.0, 90, 100.0, 4,
                List.of(MetricGroup.SLEEP, MetricGroup.HRV)));

        TrainingRecommendation recommendation = configured.recommend(highReadinessMetrics(List.of(
                new ActivitySummary(1L, DAY.minusDays(1), "running", 30, 5.0, null))));

        assertEquals(ReadinessLevel.LOW, recommendation.readiness());
    }

    @Test
    void appliesConfiguredHardSessionThresholdsAndPenalty() {
        RecommendationEngine configured = englishEngine(config(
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

    private static RecommendationEngine englishEngine(ReadinessConfig config) {
        return TestEngines.engine(config, CoachLanguage.ENGLISH);
    }

    private ReadinessComponent component(
            TrainingRecommendation recommendation, ReadinessComponentType type) {
        return recommendation.components().stream()
                .filter(component -> component.component() == type)
                .findFirst()
                .orElseThrow();
    }

    private TrendAssessment trend(
            TrainingRecommendation recommendation, ReadinessComponentType type) {
        return recommendation.trends().stream()
                .filter(trend -> trend.component() == type)
                .findFirst()
                .orElseThrow();
    }

    private TrainingMetrics metricsWithTrends(
            SleepHistory sleepHistory,
            Double hrvBaseline,
            HrvHistory hrvHistory,
            List<ActivitySummary> recentActivities) {
        return new TrainingMetrics(
                DAY,
                new SleepMetrics(DAY, 8.0, 90.0),
                new HrvMetrics(DAY, 70.0, hrvBaseline),
                new TrainingLoadMetrics(DAY, 85.0, 77.0, 8.0, 0.95),
                recentActivities,
                null,
                sleepHistory,
                hrvHistory);
    }

    private SleepHistory sleepHistory(LocalDate date, List<SleepMetrics> nights) {
        return new SleepHistory(date.minusDays(7), date.minusDays(1), nights);
    }

    private HrvHistory hrvHistory(LocalDate date, Double baseline, List<HrvMetrics> measurements) {
        return new HrvHistory(date.minusDays(7), date.minusDays(1), baseline, measurements);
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
