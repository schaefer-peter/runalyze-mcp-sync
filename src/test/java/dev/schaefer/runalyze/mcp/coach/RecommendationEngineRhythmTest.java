package dev.schaefer.runalyze.mcp.coach;

import dev.schaefer.runalyze.mcp.config.CoachLanguage;
import dev.schaefer.runalyze.mcp.config.ReadinessConfig;
import dev.schaefer.runalyze.mcp.config.WeeklyRhythm;
import dev.schaefer.runalyze.mcp.domain.ActivitySummary;
import dev.schaefer.runalyze.mcp.domain.BodyweightDose;
import dev.schaefer.runalyze.mcp.domain.HrvMetrics;
import dev.schaefer.runalyze.mcp.domain.Intensity;
import dev.schaefer.runalyze.mcp.domain.KettlebellDose;
import dev.schaefer.runalyze.mcp.domain.MetricGroup;
import dev.schaefer.runalyze.mcp.domain.ReadinessLevel;
import dev.schaefer.runalyze.mcp.domain.RunningDose;
import dev.schaefer.runalyze.mcp.domain.SessionSuggestion;
import dev.schaefer.runalyze.mcp.domain.SleepMetrics;
import dev.schaefer.runalyze.mcp.domain.Sport;
import dev.schaefer.runalyze.mcp.domain.TrainingLoadMetrics;
import dev.schaefer.runalyze.mcp.domain.TrainingMetrics;
import dev.schaefer.runalyze.mcp.domain.TrainingRecommendation;
import dev.schaefer.runalyze.mcp.domain.YogaDose;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RecommendationEngineRhythmTest {

    private static final LocalDate MONDAY = LocalDate.of(2026, 12, 28);

    @Test
    void selectsOnlyTheConfiguredSportForEachWeekdayRegardlessOfReadiness() {
        Map<DayOfWeek, String> configured = new EnumMap<>(DayOfWeek.class);
        configured.put(DayOfWeek.MONDAY, "kettlebell");
        configured.put(DayOfWeek.TUESDAY, "running");
        configured.put(DayOfWeek.WEDNESDAY, "bodyweight");
        configured.put(DayOfWeek.THURSDAY, "yoga");
        configured.put(DayOfWeek.FRIDAY, "rest");
        configured.put(DayOfWeek.SATURDAY, "kettlebell");
        configured.put(DayOfWeek.SUNDAY, "bodyweight");
        RecommendationEngine engine = TestEngines.engine(
                ReadinessConfig.defaults(), WeeklyRhythm.parse(configured), CoachLanguage.ENGLISH);

        for (DayOfWeek day : DayOfWeek.values()) {
            LocalDate date = weekDate(day);
            for (TrainingMetrics metrics : List.of(highMetrics(date), lowMetrics(date))) {
                TrainingRecommendation recommendation = engine.recommend(metrics);
                if (day == DayOfWeek.FRIDAY) {
                    assertTrue(recommendation.restDay(), "Friday must be a rest day");
                    assertNull(recommendation.primarySession());
                    assertTrue(recommendation.optionalSessions().isEmpty());
                } else {
                    assertFalse(recommendation.restDay());
                    SessionSuggestion primary = recommendation.primarySession();
                    assertNotNull(primary);
                    assertEquals(expectedSport(day), primary.sport());
                    assertTrue(recommendation.optionalSessions().isEmpty());
                }
            }
        }
    }

    @Test
    void exposesSportSpecificTypedDosesForEveryConfiguredSport() {
        RecommendationEngine engine = TestEngines.engine(
                ReadinessConfig.defaults(),
                WeeklyRhythm.parse(Map.of(
                        DayOfWeek.MONDAY, "running",
                        DayOfWeek.TUESDAY, "kettlebell",
                        DayOfWeek.WEDNESDAY, "bodyweight",
                        DayOfWeek.THURSDAY, "yoga")), CoachLanguage.ENGLISH);

        SessionSuggestion running = engine.recommend(highMetrics(weekDate(DayOfWeek.MONDAY))).primarySession();
        assertEquals(Sport.RUNNING, running.sport());
        RunningDose runningDose = (RunningDose) running.dose();
        assertTrue(runningDose.durationMinutes() > 0);
        assertNotNull(runningDose.intensity());
        assertNotNull(runningDose.workoutType());

        SessionSuggestion kettlebell = engine.recommend(highMetrics(weekDate(DayOfWeek.TUESDAY)))
                .primarySession();
        assertEquals(Sport.KETTLEBELL, kettlebell.sport());
        KettlebellDose kettlebellDose = (KettlebellDose) kettlebell.dose();
        assertTrue(kettlebellDose.durationMinutes() > 0);
        assertNotNull(kettlebellDose.intensity());
        assertTrue(kettlebellDose.rounds() > 0);
        assertTrue(kettlebellDose.workSecondsPerRound() > 0);

        SessionSuggestion bodyweight = engine.recommend(highMetrics(weekDate(DayOfWeek.WEDNESDAY)))
                .primarySession();
        assertEquals(Sport.BODYWEIGHT, bodyweight.sport());
        BodyweightDose bodyweightDose = (BodyweightDose) bodyweight.dose();
        assertTrue(bodyweightDose.durationMinutes() > 0);
        assertNotNull(bodyweightDose.intensity());
        assertTrue(bodyweightDose.sets() > 0);
        assertTrue(bodyweightDose.repsPerSet() > 0);

        SessionSuggestion yoga = engine.recommend(highMetrics(weekDate(DayOfWeek.THURSDAY)))
                .primarySession();
        assertEquals(Sport.YOGA, yoga.sport());
        YogaDose yogaDose = (YogaDose) yoga.dose();
        assertTrue(yogaDose.durationMinutes() > 0);
        assertNotNull(yogaDose.intensity());
        assertNotNull(yogaDose.focus());
    }

    @Test
    void producesRestDayRecommendationWithReadinessAndRationale() {
        RecommendationEngine engine = TestEngines.engine(
                ReadinessConfig.defaults(),
                WeeklyRhythm.parse(Map.of(DayOfWeek.TUESDAY, "rest")), CoachLanguage.ENGLISH);
        LocalDate tuesday = weekDate(DayOfWeek.TUESDAY);

        TrainingRecommendation recommendation = engine.recommend(highMetrics(tuesday));

        assertTrue(recommendation.restDay());
        assertNull(recommendation.primarySession());
        assertTrue(recommendation.optionalSessions().isEmpty());
        assertEquals(ReadinessLevel.HIGH, recommendation.readiness());
        assertTrue(recommendation.readinessScore() >= 80);
        assertNotNull(recommendation.summary());
        assertTrue(recommendation.summary().toLowerCase().contains("rest"));
        assertTrue(recommendation.rationale().stream()
                .anyMatch(reason -> reason.toLowerCase().contains("rest day")));
        assertFalse(recommendation.components().isEmpty());
        assertNotNull(recommendation.generatedAt());
    }

    @Test
    void restDayStaysDistinctFromMissingData() {
        RecommendationEngine engineWithRequiredData = TestEngines.engine(
                configWithoutRequiredMetrics(),
                WeeklyRhythm.parse(Map.of(DayOfWeek.TUESDAY, "rest")), CoachLanguage.ENGLISH);
        LocalDate tuesday = weekDate(DayOfWeek.TUESDAY);

        TrainingRecommendation withoutAnyMetrics = engineWithRequiredData.recommend(
                TrainingMetrics.empty(tuesday));

        assertTrue(withoutAnyMetrics.restDay());
        assertNull(withoutAnyMetrics.primarySession());
        assertEquals(ReadinessLevel.UNKNOWN, withoutAnyMetrics.readiness());
        assertEquals(List.of(MetricGroup.SLEEP, MetricGroup.HRV, MetricGroup.TRAINING_LOAD,
                MetricGroup.ACTIVITIES), withoutAnyMetrics.missingMetrics());
        assertTrue(withoutAnyMetrics.rationale().stream()
                .anyMatch(reason -> reason.toLowerCase().contains("rest day")));
        assertTrue(withoutAnyMetrics.rationale().stream()
                .anyMatch(reason -> reason.contains("No sleep, HRV or training load data")));
    }

    @Test
    void configuredRestDayWithMissingRequiredMetricsPublishesRestDayRecommendation() {
        RecommendationEngine engine = TestEngines.engine(
                ReadinessConfig.defaults(),
                WeeklyRhythm.parse(Map.of(DayOfWeek.TUESDAY, "rest")), CoachLanguage.ENGLISH);
        LocalDate tuesday = weekDate(DayOfWeek.TUESDAY);

        TrainingRecommendation recommendation = engine.recommend(TrainingMetrics.empty(tuesday));

        assertTrue(recommendation.restDay());
        assertNull(recommendation.primarySession());
        assertEquals(ReadinessLevel.UNKNOWN, recommendation.readiness());
        assertEquals(List.of(MetricGroup.SLEEP, MetricGroup.HRV, MetricGroup.TRAINING_LOAD,
                MetricGroup.ACTIVITIES), recommendation.missingMetrics());
        assertTrue(recommendation.rationale().stream()
                .anyMatch(reason -> reason.contains("Weekly rhythm: rest day")));
    }

    @Test
    void marksBuiltInBaselineTemplatesAsProvisionalInRationale() {
        RecommendationEngine engine = TestEngines.engine(
                ReadinessConfig.defaults(),
                WeeklyRhythm.parse(Map.of(DayOfWeek.TUESDAY, "running")), CoachLanguage.ENGLISH);

        TrainingRecommendation recommendation = engine.recommend(highMetrics(weekDate(DayOfWeek.TUESDAY)));

        assertFalse(recommendation.restDay());
        assertTrue(recommendation.rationale().stream()
                .anyMatch(reason -> reason.toLowerCase().contains("provisional")));
        assertTrue(recommendation.rationale().stream()
                .anyMatch(reason -> reason.contains("Weekly rhythm: RUNNING on TUESDAY")));
    }

    @Test
    void structuredSessionDataSurvivesJsonSerializationRoundTrip() {
        RecommendationEngine engine = TestEngines.engine(
                ReadinessConfig.defaults(),
                WeeklyRhythm.parse(Map.of(DayOfWeek.TUESDAY, "kettlebell")), CoachLanguage.ENGLISH);
        TrainingRecommendation recommendation = engine.recommend(highMetrics(weekDate(DayOfWeek.TUESDAY)));
        JsonMapper mapper = new JsonMapper();

        String json = mapper.writeValueAsString(recommendation);
        TrainingRecommendation restored = mapper.readValue(json, TrainingRecommendation.class);

        assertFalse(restored.restDay());
        assertEquals(Sport.KETTLEBELL, restored.primarySession().sport());
        KettlebellDose dose = (KettlebellDose) restored.primarySession().dose();
        assertEquals(Intensity.MODERATE, dose.intensity());
        assertTrue(json.contains("\"doseType\":\"KETTLEBELL\""), () -> "json=" + json);
        assertTrue(json.contains("\"rounds\":"), () -> "json=" + json);
    }

    private LocalDate weekDate(DayOfWeek day) {
        return MONDAY.plusDays(day.getValue() - 1L);
    }

    private Sport expectedSport(DayOfWeek day) {
        return switch (day) {
            case MONDAY, SATURDAY -> Sport.KETTLEBELL;
            case TUESDAY -> Sport.RUNNING;
            case WEDNESDAY, SUNDAY -> Sport.BODYWEIGHT;
            case THURSDAY -> Sport.YOGA;
            case FRIDAY -> throw new IllegalArgumentException("rest day has no sport");
        };
    }

    private TrainingMetrics highMetrics(LocalDate date) {
        return new TrainingMetrics(
                date,
                new SleepMetrics(date, 8.0, 90.0),
                new HrvMetrics(date, 70.0, 60.0),
                new TrainingLoadMetrics(date, 85.0, 77.0, 8.0, 0.95),
                List.of(new ActivitySummary(1L, date.minusDays(1), "running", 30, 5.0, null)));
    }

    private TrainingMetrics lowMetrics(LocalDate date) {
        return new TrainingMetrics(
                date,
                new SleepMetrics(date, 5.0, 35.0),
                new HrvMetrics(date, 45.0, 60.0),
                new TrainingLoadMetrics(date, 80.0, 100.0, -20.0, 1.6),
                List.of(new ActivitySummary(1L, date.minusDays(1), "running", 30, 5.0, null)));
    }

    private ReadinessConfig configWithoutRequiredMetrics() {
        return new ReadinessConfig(
                0.30, 0.35, 0.35, 0.10, 0.10,
                80, 55, 10.0, 90, 100.0, 4, List.of());
    }
}
