package dev.schaefer.runalyze.mcp.coach;

import dev.schaefer.runalyze.mcp.config.CoachLanguage;
import dev.schaefer.runalyze.mcp.config.DoseAdjustmentConfig;
import dev.schaefer.runalyze.mcp.config.LowReadinessAction;
import dev.schaefer.runalyze.mcp.config.ReadinessConfig;
import dev.schaefer.runalyze.mcp.config.WeeklyRhythm;
import dev.schaefer.runalyze.mcp.domain.ActivitySummary;
import dev.schaefer.runalyze.mcp.domain.HrvMetrics;
import dev.schaefer.runalyze.mcp.domain.ReadinessLevel;
import dev.schaefer.runalyze.mcp.domain.RunningDose;
import dev.schaefer.runalyze.mcp.domain.ScheduleDeviation;
import dev.schaefer.runalyze.mcp.domain.ScheduleExceptionEntry;
import dev.schaefer.runalyze.mcp.domain.ScheduleExceptionOutcome;
import dev.schaefer.runalyze.mcp.domain.SessionOmission;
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
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RecommendationEngineScheduleExceptionTest {

    private static final LocalDate TUESDAY = LocalDate.of(2026, 12, 29);
    private static final LocalDate WEDNESDAY = LocalDate.of(2026, 12, 30);
    private static final LocalDate THURSDAY = LocalDate.of(2026, 12, 31);

    @Test
    void skipExceptionSkipsSessionIdentifiesDeviationAndDoesNotCatchUp() {
        RecommendationEngine engine = engineWithDefaultLikeRhythm();
        List<ScheduleExceptionEntry> exceptions = List.of(ScheduleExceptionEntry.skip(TUESDAY));

        TrainingRecommendation recommendation = engine.recommend(highMetrics(TUESDAY), exceptions);

        assertEquals(ReadinessLevel.HIGH, recommendation.readiness());
        assertFalse(recommendation.restDay());
        assertNull(recommendation.primarySession());
        assertNull(recommendation.omittedSession());
        assertTrue(recommendation.optionalSessions().isEmpty());
        ScheduleDeviation deviation = recommendation.scheduleDeviation();
        assertNotNull(deviation);
        assertEquals(ScheduleExceptionOutcome.SKIP, deviation.outcome());
        assertEquals(TUESDAY, deviation.exceptionDate());
        assertNull(deviation.targetDate());
        assertEquals(Sport.RUNNING, deviation.sourceSport());
        assertNull(deviation.effectiveSport());
        assertTrue(deviation.explanation().contains("skipped"));
        assertTrue(deviation.explanation().contains("RUNNING"));
        assertTrue(recommendation.rationale().contains(deviation.explanation()));
        assertTrue(recommendation.summary().toLowerCase().contains("skip"));

        TrainingRecommendation nextDay = engine.recommend(highMetrics(WEDNESDAY), exceptions);
        assertEquals(Sport.KETTLEBELL, nextDay.primarySession().sport());
        assertNull(nextDay.scheduleDeviation());

        TrainingRecommendation nextWeek = engine.recommend(
                highMetrics(TUESDAY.plusDays(7)), exceptions);
        assertEquals(Sport.RUNNING, nextWeek.primarySession().sport());
        assertNull(nextWeek.scheduleDeviation());
    }

    @Test
    void substituteExceptionChangesSportForDateAndIdentifiesDeviationWithoutChangingRhythm() {
        RecommendationEngine engine = engineWithDefaultLikeRhythm();
        List<ScheduleExceptionEntry> exceptions = List.of(ScheduleExceptionEntry.substitute(TUESDAY, Sport.YOGA));

        TrainingRecommendation recommendation = engine.recommend(highMetrics(TUESDAY), exceptions);

        assertFalse(recommendation.restDay());
        SessionSuggestion session = recommendation.primarySession();
        assertNotNull(session);
        assertEquals(Sport.YOGA, session.sport());
        assertNotNull(((YogaDose) session.dose()).intensity());
        assertTrue(((YogaDose) session.dose()).durationMinutes() > 0);
        ScheduleDeviation deviation = recommendation.scheduleDeviation();
        assertNotNull(deviation);
        assertEquals(ScheduleExceptionOutcome.SUBSTITUTE, deviation.outcome());
        assertEquals(TUESDAY, deviation.exceptionDate());
        assertEquals(Sport.RUNNING, deviation.sourceSport());
        assertEquals(Sport.YOGA, deviation.effectiveSport());
        assertTrue(deviation.explanation().contains("substituted YOGA"));
        assertTrue(recommendation.rationale().contains(deviation.explanation()));
        assertTrue(recommendation.summary().contains("YOGA"));

        TrainingRecommendation nextWeek = engine.recommend(
                highMetrics(TUESDAY.plusDays(7)), exceptions);
        assertEquals(Sport.RUNNING, nextWeek.primarySession().sport());
        assertNull(nextWeek.scheduleDeviation());
    }

    @Test
    void moveExceptionAffectsSourceAndTargetDatesWithoutCascadeOrDuplicateSession() {
        WeeklyRhythm rhythm = WeeklyRhythm.parse(Map.of(
                DayOfWeek.MONDAY, "kettlebell",
                DayOfWeek.TUESDAY, "running",
                DayOfWeek.WEDNESDAY, "rest",
                DayOfWeek.THURSDAY, "running",
                DayOfWeek.FRIDAY, "kettlebell",
                DayOfWeek.SATURDAY, "running",
                DayOfWeek.SUNDAY, "running"));
        RecommendationEngine engine = TestEngines.engine(
                ReadinessConfig.defaults(), rhythm, CoachLanguage.ENGLISH);
        List<ScheduleExceptionEntry> exceptions = List.of(ScheduleExceptionEntry.move(TUESDAY, WEDNESDAY));

        TrainingRecommendation source = engine.recommend(highMetrics(TUESDAY), exceptions);
        assertFalse(source.restDay());
        assertNull(source.primarySession());
        assertNull(source.omittedSession());
        assertTrue(source.optionalSessions().isEmpty());
        ScheduleDeviation sourceDeviation = source.scheduleDeviation();
        assertNotNull(sourceDeviation);
        assertEquals(ScheduleExceptionOutcome.MOVE, sourceDeviation.outcome());
        assertEquals(TUESDAY, sourceDeviation.exceptionDate());
        assertEquals(WEDNESDAY, sourceDeviation.targetDate());
        assertEquals(Sport.RUNNING, sourceDeviation.sourceSport());
        assertNull(sourceDeviation.effectiveSport());
        assertTrue(source.summary().contains("moved to 2026-12-30"));

        TrainingRecommendation target = engine.recommend(highMetrics(WEDNESDAY), exceptions);
        assertFalse(target.restDay());
        assertTrue(target.optionalSessions().isEmpty());
        SessionSuggestion moved = target.primarySession();
        assertNotNull(moved);
        assertEquals(Sport.RUNNING, moved.sport());
        assertTrue(((RunningDose) moved.dose()).durationMinutes() > 0);
        ScheduleDeviation targetDeviation = target.scheduleDeviation();
        assertNotNull(targetDeviation);
        assertEquals(ScheduleExceptionOutcome.MOVE, targetDeviation.outcome());
        assertEquals(TUESDAY, targetDeviation.exceptionDate());
        assertEquals(WEDNESDAY, targetDeviation.targetDate());
        assertEquals(Sport.RUNNING, targetDeviation.sourceSport());
        assertEquals(Sport.RUNNING, targetDeviation.effectiveSport());
        assertTrue(targetDeviation.explanation().contains("moved from 2026-12-29"));
        assertTrue(targetDeviation.explanation().contains("rest day"));
        assertTrue(target.rationale().contains(targetDeviation.explanation()));

        TrainingRecommendation dayAfter = engine.recommend(highMetrics(THURSDAY), exceptions);
        assertEquals(Sport.RUNNING, dayAfter.primarySession().sport());
        assertNull(dayAfter.scheduleDeviation());

        TrainingRecommendation nextWeekTarget = engine.recommend(
                highMetrics(WEDNESDAY.plusDays(7)), exceptions);
        assertTrue(nextWeekTarget.restDay());
        assertNull(nextWeekTarget.primarySession());
        assertNull(nextWeekTarget.scheduleDeviation());

        TrainingRecommendation nextWeekSource = engine.recommend(
                highMetrics(TUESDAY.plusDays(7)), exceptions);
        assertEquals(Sport.RUNNING, nextWeekSource.primarySession().sport());
        assertNull(nextWeekSource.scheduleDeviation());
    }

    @Test
    void moveExceptionCanTargetAConfiguredRestDay() {
        WeeklyRhythm rhythm = WeeklyRhythm.parse(Map.of(
                DayOfWeek.TUESDAY, "running",
                DayOfWeek.FRIDAY, "rest"));
        RecommendationEngine engine = TestEngines.engine(
                ReadinessConfig.defaults(), rhythm, CoachLanguage.ENGLISH);
        LocalDate friday = LocalDate.of(2027, 1, 1);
        List<ScheduleExceptionEntry> exceptions = List.of(ScheduleExceptionEntry.move(TUESDAY, friday));

        TrainingRecommendation target = engine.recommend(highMetrics(friday), exceptions);

        assertFalse(target.restDay());
        assertEquals(Sport.RUNNING, target.primarySession().sport());
        assertNotNull(target.scheduleDeviation());
        assertTrue(target.scheduleDeviation().explanation().contains("rest day"));
    }

    @Test
    void readinessAdjustmentAppliesToSubstitutedSportAfterExceptionResolution() {
        WeeklyRhythm rhythm = WeeklyRhythm.defaults();
        RecommendationEngine reduceEngine = TestEngines.engine(
                ReadinessConfig.defaults(), rhythm, DoseAdjustmentConfig.defaults(), CoachLanguage.ENGLISH);
        List<ScheduleExceptionEntry> exceptions = List.of(ScheduleExceptionEntry.substitute(TUESDAY, Sport.YOGA));

        TrainingRecommendation reduced = reduceEngine.recommend(lowMetrics(TUESDAY), exceptions);

        assertEquals(ReadinessLevel.LOW, reduced.readiness());
        SessionSuggestion session = reduced.primarySession();
        assertNotNull(session);
        assertEquals(Sport.YOGA, session.sport());
        YogaDose baseline = (YogaDose) session.baselineDose();
        YogaDose adjusted = (YogaDose) session.dose();
        assertEquals(25, baseline.durationMinutes());
        assertEquals(15, adjusted.durationMinutes());
        assertEquals(ScheduleExceptionOutcome.SUBSTITUTE, reduced.scheduleDeviation().outcome());
        assertEquals(Sport.YOGA, reduced.scheduleDeviation().effectiveSport());
        assertTrue(session.adjustmentReasons().stream()
                .anyMatch(reason -> reason.explanation().contains("YOGA")));

        RecommendationEngine omitEngine = TestEngines.engine(
                ReadinessConfig.defaults(), rhythm,
                new DoseAdjustmentConfig(LowReadinessAction.OMIT), CoachLanguage.ENGLISH);
        TrainingRecommendation omitted = omitEngine.recommend(lowMetrics(TUESDAY), exceptions);

        assertNull(omitted.primarySession());
        SessionOmission omission = omitted.omittedSession();
        assertNotNull(omission);
        assertEquals(Sport.YOGA, omission.sport());
        assertEquals(25, ((YogaDose) omission.baselineDose()).durationMinutes());
        assertEquals(ScheduleExceptionOutcome.SUBSTITUTE, omitted.scheduleDeviation().outcome());
        assertEquals(Sport.YOGA, omitted.scheduleDeviation().effectiveSport());
        assertTrue(omitted.summary().contains("YOGA"));
        assertTrue(omitted.rationale().contains(omitted.scheduleDeviation().explanation()));
    }

    @Test
    void readinessAdjustmentAppliesToMovedInSessionOnTargetDate() {
        RecommendationEngine omitEngine = TestEngines.engine(
                ReadinessConfig.defaults(),
                WeeklyRhythm.defaults(),
                new DoseAdjustmentConfig(LowReadinessAction.OMIT), CoachLanguage.ENGLISH);
        List<ScheduleExceptionEntry> exceptions = List.of(ScheduleExceptionEntry.move(TUESDAY, WEDNESDAY));

        TrainingRecommendation target = omitEngine.recommend(lowMetrics(WEDNESDAY), exceptions);

        assertNull(target.primarySession());
        SessionOmission omission = target.omittedSession();
        assertNotNull(omission);
        assertEquals(Sport.RUNNING, omission.sport());
        assertEquals(ScheduleExceptionOutcome.MOVE, target.scheduleDeviation().outcome());
        assertEquals(Sport.RUNNING, target.scheduleDeviation().effectiveSport());
        assertTrue(target.summary().contains("RUNNING"));
    }

    @Test
    void skipAndMoveOutRestOutcomeWithMissingRequiredMetricsDoesNotBlockRecommendation() {
        RecommendationEngine engine = TestEngines.engine(
                ReadinessConfig.defaults(),
                WeeklyRhythm.parse(Map.of(
                        DayOfWeek.TUESDAY, "running",
                        DayOfWeek.WEDNESDAY, "rest")),
                CoachLanguage.ENGLISH);
        List<ScheduleExceptionEntry> skip = List.of(ScheduleExceptionEntry.skip(TUESDAY));

        TrainingRecommendation skipped = engine.recommend(TrainingMetrics.empty(TUESDAY), skip);

        assertEquals(ReadinessLevel.UNKNOWN, skipped.readiness());
        assertFalse(skipped.restDay());
        assertNull(skipped.primarySession());
        assertEquals(ScheduleExceptionOutcome.SKIP, skipped.scheduleDeviation().outcome());
        assertEquals(4, skipped.missingMetrics().size());
        assertTrue(skipped.rationale().stream()
                .anyMatch(reason -> reason.contains("No sleep, HRV or training load data")));
        assertTrue(skipped.rationale().stream()
                .anyMatch(reason -> reason.contains("not medical advice")));

        List<ScheduleExceptionEntry> move = List.of(
                ScheduleExceptionEntry.move(TUESDAY, WEDNESDAY));
        TrainingRecommendation movedOut = engine.recommend(TrainingMetrics.empty(TUESDAY), move);

        assertEquals(ReadinessLevel.UNKNOWN, movedOut.readiness());
        assertFalse(movedOut.restDay());
        assertNull(movedOut.primarySession());
        assertEquals(ScheduleExceptionOutcome.MOVE, movedOut.scheduleDeviation().outcome());
        assertEquals(4, movedOut.missingMetrics().size());
    }

    @Test
    void scheduleDeviationSurvivesJsonSerializationRoundTrip() {
        RecommendationEngine engine = engineWithDefaultLikeRhythm();
        TrainingRecommendation recommendation = engine.recommend(
                highMetrics(TUESDAY), List.of(ScheduleExceptionEntry.substitute(TUESDAY, Sport.YOGA)));
        JsonMapper mapper = new JsonMapper();

        String json = mapper.writeValueAsString(recommendation);
        TrainingRecommendation restored = mapper.readValue(json, TrainingRecommendation.class);

        assertEquals(recommendation.scheduleDeviation(), restored.scheduleDeviation());
        assertEquals(Sport.YOGA, restored.primarySession().sport());
    }

    private RecommendationEngine engineWithDefaultLikeRhythm() {
        return TestEngines.engine(
                ReadinessConfig.defaults(),
                WeeklyRhythm.parse(Map.of(
                        DayOfWeek.MONDAY, "kettlebell",
                        DayOfWeek.TUESDAY, "running",
                        DayOfWeek.WEDNESDAY, "kettlebell",
                        DayOfWeek.THURSDAY, "running",
                        DayOfWeek.FRIDAY, "kettlebell",
                        DayOfWeek.SATURDAY, "running",
                        DayOfWeek.SUNDAY, "running")), CoachLanguage.ENGLISH);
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
}
