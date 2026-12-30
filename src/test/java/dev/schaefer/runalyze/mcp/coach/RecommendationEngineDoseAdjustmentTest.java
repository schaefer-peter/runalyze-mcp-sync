package dev.schaefer.runalyze.mcp.coach;

import dev.schaefer.runalyze.mcp.config.CoachLanguage;
import dev.schaefer.runalyze.mcp.config.DoseAdjustmentConfig;
import dev.schaefer.runalyze.mcp.config.LowReadinessAction;
import dev.schaefer.runalyze.mcp.config.ReadinessConfig;
import dev.schaefer.runalyze.mcp.config.WeeklyRhythm;
import dev.schaefer.runalyze.mcp.domain.ActivitySummary;
import dev.schaefer.runalyze.mcp.domain.AdjustmentReason;
import dev.schaefer.runalyze.mcp.domain.AdjustmentReasonCode;
import dev.schaefer.runalyze.mcp.domain.BodyweightDose;
import dev.schaefer.runalyze.mcp.domain.HrvMetrics;
import dev.schaefer.runalyze.mcp.domain.Intensity;
import dev.schaefer.runalyze.mcp.domain.KettlebellDose;
import dev.schaefer.runalyze.mcp.domain.ReadinessLevel;
import dev.schaefer.runalyze.mcp.domain.RunningDose;
import dev.schaefer.runalyze.mcp.domain.RunningWorkoutType;
import dev.schaefer.runalyze.mcp.domain.SessionOmission;
import dev.schaefer.runalyze.mcp.domain.SessionSuggestion;
import dev.schaefer.runalyze.mcp.domain.SleepMetrics;
import dev.schaefer.runalyze.mcp.domain.Sport;
import dev.schaefer.runalyze.mcp.domain.TrainingLoadMetrics;
import dev.schaefer.runalyze.mcp.domain.TrainingMetrics;
import dev.schaefer.runalyze.mcp.domain.TrainingRecommendation;
import dev.schaefer.runalyze.mcp.domain.YogaDose;
import dev.schaefer.runalyze.mcp.domain.YogaFocus;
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

class RecommendationEngineDoseAdjustmentTest {

    private static final LocalDate DAY = LocalDate.of(2026, 12, 29);
    private static final LocalDate WEEK_START = LocalDate.of(2026, 12, 28);

    @Test
    void reducesRunningDoseForLowReadinessAndExposesBaselineAndReason() {
        RecommendationEngine engine = TestEngines.engine(
                ReadinessConfig.defaults(),
                WeeklyRhythm.parse(Map.of(DayOfWeek.TUESDAY, "running")), CoachLanguage.ENGLISH);

        TrainingRecommendation recommendation = engine.recommend(lowMetrics(DAY));

        assertEquals(ReadinessLevel.LOW, recommendation.readiness());
        assertFalse(recommendation.restDay());
        SessionSuggestion session = recommendation.primarySession();
        assertNotNull(session);
        assertEquals(Sport.RUNNING, session.sport());

        RunningDose baseline = (RunningDose) session.baselineDose();
        assertEquals(45, baseline.durationMinutes());
        assertEquals(Intensity.EASY, baseline.intensity());
        assertEquals(RunningWorkoutType.AEROBIC_BASE, baseline.workoutType());

        RunningDose adjusted = (RunningDose) session.dose();
        assertEquals(25, adjusted.durationMinutes());
        assertEquals(Intensity.RECOVERY, adjusted.intensity());
        assertEquals(RunningWorkoutType.RECOVERY, adjusted.workoutType());

        assertFalse(session.adjustmentReasons().isEmpty());
        AdjustmentReason reason = session.adjustmentReasons().get(0);
        assertEquals(AdjustmentReasonCode.LOW_READINESS_REDUCED_DOSE, reason.code());
        assertTrue(reason.explanation().contains("Low readiness"));
        assertTrue(reason.explanation().contains("45"));
        assertTrue(reason.explanation().contains("25"));
        assertTrue(recommendation.rationale().contains(reason.explanation()));
    }

    @Test
    void omitsSessionForLowReadinessWhenConfiguredWhileKeepingRestDayFalse() {
        RecommendationEngine engine = TestEngines.engine(
                ReadinessConfig.defaults(),
                WeeklyRhythm.parse(Map.of(DayOfWeek.TUESDAY, "running")),
                new DoseAdjustmentConfig(LowReadinessAction.OMIT), CoachLanguage.ENGLISH);

        TrainingRecommendation recommendation = engine.recommend(lowMetrics(DAY));

        assertEquals(ReadinessLevel.LOW, recommendation.readiness());
        assertFalse(recommendation.restDay());
        assertNull(recommendation.primarySession());
        assertTrue(recommendation.optionalSessions().isEmpty());
        SessionOmission omission = recommendation.omittedSession();
        assertNotNull(omission);
        assertEquals(Sport.RUNNING, omission.sport());
        RunningDose baseline = (RunningDose) omission.baselineDose();
        assertEquals(45, baseline.durationMinutes());
        assertEquals(Intensity.EASY, baseline.intensity());
        assertEquals(RunningWorkoutType.AEROBIC_BASE, baseline.workoutType());
        assertEquals(1, omission.adjustmentReasons().size());
        AdjustmentReason reason = omission.adjustmentReasons().get(0);
        assertEquals(AdjustmentReasonCode.LOW_READINESS_OMITTED_SESSION, reason.code());
        assertTrue(reason.explanation().contains("omitted"));
        assertTrue(reason.explanation().contains("45"));
        assertTrue(recommendation.rationale().contains(reason.explanation()));
        assertTrue(recommendation.summary().toLowerCase().contains("omit"));
    }

    @Test
    void omissionConfigurationDoesNotOmitModerateOrHighSessions() {
        RecommendationEngine engine = TestEngines.engine(
                ReadinessConfig.defaults(),
                WeeklyRhythm.parse(Map.of(DayOfWeek.TUESDAY, "running")),
                new DoseAdjustmentConfig(LowReadinessAction.OMIT), CoachLanguage.ENGLISH);

        for (TrainingMetrics metrics : List.of(moderateMetrics(DAY), highMetrics(DAY))) {
            TrainingRecommendation recommendation = engine.recommend(metrics);
            assertFalse(recommendation.restDay());
            assertNotNull(recommendation.primarySession());
            assertNull(recommendation.omittedSession());
        }
    }

    @Test
    void doseAdjustmentTransparencySurvivesJsonSerializationRoundTrip() {
        RecommendationEngine reduceEngine = TestEngines.engine(
                ReadinessConfig.defaults(),
                WeeklyRhythm.parse(Map.of(DayOfWeek.TUESDAY, "running")), CoachLanguage.ENGLISH);
        JsonMapper mapper = new JsonMapper();

        String reducedJson = mapper.writeValueAsString(reduceEngine.recommend(lowMetrics(DAY)));
        TrainingRecommendation restoredReduced =
                mapper.readValue(reducedJson, TrainingRecommendation.class);
        SessionSuggestion restoredSession = restoredReduced.primarySession();
        assertEquals(45, ((RunningDose) restoredSession.baselineDose()).durationMinutes());
        assertEquals(25, ((RunningDose) restoredSession.dose()).durationMinutes());
        assertEquals(AdjustmentReasonCode.LOW_READINESS_REDUCED_DOSE,
                restoredSession.adjustmentReasons().get(0).code());

        RecommendationEngine omitEngine = TestEngines.engine(
                ReadinessConfig.defaults(),
                WeeklyRhythm.parse(Map.of(DayOfWeek.TUESDAY, "running")),
                new DoseAdjustmentConfig(LowReadinessAction.OMIT), CoachLanguage.ENGLISH);
        String omittedJson = mapper.writeValueAsString(omitEngine.recommend(lowMetrics(DAY)));
        TrainingRecommendation restoredOmitted =
                mapper.readValue(omittedJson, TrainingRecommendation.class);
        assertNull(restoredOmitted.primarySession());
        assertNotNull(restoredOmitted.omittedSession());
        assertEquals(45, ((RunningDose) restoredOmitted.omittedSession().baselineDose()).durationMinutes());
        assertEquals(AdjustmentReasonCode.LOW_READINESS_OMITTED_SESSION,
                restoredOmitted.omittedSession().adjustmentReasons().get(0).code());
    }

    @Test
    void keepsModerateAndHighWithinBaselineWithoutUpwardAdjustmentsForEverySport() {
        RecommendationEngine engine = TestEngines.engine(
                ReadinessConfig.defaults(),
                WeeklyRhythm.parse(Map.of(
                        DayOfWeek.MONDAY, "running",
                        DayOfWeek.TUESDAY, "kettlebell",
                        DayOfWeek.WEDNESDAY, "bodyweight",
                        DayOfWeek.THURSDAY, "yoga")), CoachLanguage.ENGLISH);

        for (int offset = 0; offset < 4; offset++) {
            LocalDate date = WEEK_START.plusDays(offset);
            for (TrainingMetrics metrics : List.of(moderateMetrics(date), highMetrics(date))) {
                TrainingRecommendation recommendation = engine.recommend(metrics);

                assertTrue(recommendation.readiness() == ReadinessLevel.MODERATE
                        || recommendation.readiness() == ReadinessLevel.HIGH);
                SessionSuggestion session = recommendation.primarySession();
                assertNotNull(session);
                assertEquals(session.baselineDose(), session.dose());
                assertTrue(session.adjustmentReasons().isEmpty());
            }
        }
    }

    @Test
    void appliesSportSpecificDiscreteReductionsWithoutSubstitutingSport() {
        RecommendationEngine engine = TestEngines.engine(
                ReadinessConfig.defaults(),
                WeeklyRhythm.parse(Map.of(
                        DayOfWeek.MONDAY, "running",
                        DayOfWeek.TUESDAY, "kettlebell",
                        DayOfWeek.WEDNESDAY, "bodyweight",
                        DayOfWeek.THURSDAY, "yoga")), CoachLanguage.ENGLISH);

        SessionSuggestion running = sessionFor(engine, WEEK_START, Sport.RUNNING);
        RunningDose runningBaseline = (RunningDose) running.baselineDose();
        RunningDose runningAdjusted = (RunningDose) running.dose();
        assertEquals(45, runningBaseline.durationMinutes());
        assertEquals(25, runningAdjusted.durationMinutes());
        assertEquals(Intensity.RECOVERY, runningAdjusted.intensity());
        assertEquals(RunningWorkoutType.RECOVERY, runningAdjusted.workoutType());

        SessionSuggestion kettlebell = sessionFor(engine, WEEK_START.plusDays(1), Sport.KETTLEBELL);
        KettlebellDose kettlebellBaseline = (KettlebellDose) kettlebell.baselineDose();
        KettlebellDose kettlebellAdjusted = (KettlebellDose) kettlebell.dose();
        assertEquals(25, kettlebellBaseline.durationMinutes());
        assertEquals(Intensity.MODERATE, kettlebellBaseline.intensity());
        assertEquals(4, kettlebellBaseline.rounds());
        assertEquals(240, kettlebellBaseline.workSecondsPerRound());
        assertEquals(15, kettlebellAdjusted.durationMinutes());
        assertEquals(Intensity.EASY, kettlebellAdjusted.intensity());
        assertEquals(2, kettlebellAdjusted.rounds());
        assertEquals(180, kettlebellAdjusted.workSecondsPerRound());
        assertTrue(kettlebell.adjustmentReasons().stream()
                .anyMatch(reason -> reason.explanation().contains("KETTLEBELL")));

        SessionSuggestion bodyweight = sessionFor(engine, WEEK_START.plusDays(2), Sport.BODYWEIGHT);
        BodyweightDose bodyweightBaseline = (BodyweightDose) bodyweight.baselineDose();
        BodyweightDose bodyweightAdjusted = (BodyweightDose) bodyweight.dose();
        assertEquals(15, bodyweightBaseline.durationMinutes());
        assertEquals(Intensity.EASY, bodyweightBaseline.intensity());
        assertEquals(3, bodyweightBaseline.sets());
        assertEquals(10, bodyweightBaseline.repsPerSet());
        assertEquals(10, bodyweightAdjusted.durationMinutes());
        assertEquals(Intensity.RECOVERY, bodyweightAdjusted.intensity());
        assertEquals(2, bodyweightAdjusted.sets());
        assertEquals(8, bodyweightAdjusted.repsPerSet());

        SessionSuggestion yoga = sessionFor(engine, WEEK_START.plusDays(3), Sport.YOGA);
        YogaDose yogaBaseline = (YogaDose) yoga.baselineDose();
        YogaDose yogaAdjusted = (YogaDose) yoga.dose();
        assertEquals(25, yogaBaseline.durationMinutes());
        assertEquals(Intensity.RECOVERY, yogaBaseline.intensity());
        assertEquals(YogaFocus.MOBILITY, yogaBaseline.focus());
        assertEquals(15, yogaAdjusted.durationMinutes());
        assertEquals(Intensity.RECOVERY, yogaAdjusted.intensity());
        assertEquals(YogaFocus.RECOVERY, yogaAdjusted.focus());
    }

    @Test
    void appliesSameDiscreteDoseForDifferentScoresWithinSameReadinessLevel() {
        RecommendationEngine engine = TestEngines.engine(
                ReadinessConfig.defaults(),
                WeeklyRhythm.parse(Map.of(DayOfWeek.TUESDAY, "running")), CoachLanguage.ENGLISH);

        TrainingRecommendation lowA = engine.recommend(metricsWithRunalyzeReadiness(DAY, 10.0));
        TrainingRecommendation lowB = engine.recommend(metricsWithRunalyzeReadiness(DAY, 50.0));
        assertEquals(ReadinessLevel.LOW, lowA.readiness());
        assertEquals(ReadinessLevel.LOW, lowB.readiness());
        assertEquals(lowA.primarySession().dose(), lowB.primarySession().dose());

        TrainingRecommendation moderateA = engine.recommend(metricsWithRunalyzeReadiness(DAY, 60.0));
        TrainingRecommendation moderateB = engine.recommend(metricsWithRunalyzeReadiness(DAY, 79.0));
        assertEquals(ReadinessLevel.MODERATE, moderateA.readiness());
        assertEquals(ReadinessLevel.MODERATE, moderateB.readiness());
        assertEquals(moderateA.primarySession().dose(), moderateB.primarySession().dose());
        assertEquals(moderateA.primarySession().baselineDose(), moderateA.primarySession().dose());
    }

    @Test
    void omitsSessionConservativelyForUnknownReadinessWhenConfigured() {
        RecommendationEngine engine = TestEngines.engine(
                new ReadinessConfig(
                        0.30, 0.35, 0.35, 0.10, 0.10,
                        80, 55, 10.0, 90, 100.0, 4, List.of()),
                WeeklyRhythm.parse(Map.of(DayOfWeek.TUESDAY, "running")),
                new DoseAdjustmentConfig(LowReadinessAction.OMIT), CoachLanguage.ENGLISH);

        TrainingRecommendation recommendation = engine.recommend(TrainingMetrics.empty(DAY));

        assertEquals(ReadinessLevel.UNKNOWN, recommendation.readiness());
        assertFalse(recommendation.restDay());
        assertNull(recommendation.primarySession());
        SessionOmission omission = recommendation.omittedSession();
        assertNotNull(omission);
        assertEquals(Sport.RUNNING, omission.sport());
        assertEquals(AdjustmentReasonCode.UNKNOWN_READINESS_OMITTED_SESSION,
                omission.adjustmentReasons().get(0).code());
        assertTrue(omission.adjustmentReasons().get(0).explanation().contains("Unknown readiness"));
        assertTrue(recommendation.summary().contains("Unknown readiness"));
    }

    @Test
    void usesConservativeReducedVariantForUnknownReadiness() {
        RecommendationEngine engine = TestEngines.engine(
                new ReadinessConfig(
                        0.30, 0.35, 0.35, 0.10, 0.10,
                        80, 55, 10.0, 90, 100.0, 4, List.of()),
                WeeklyRhythm.parse(Map.of(DayOfWeek.TUESDAY, "running")), CoachLanguage.ENGLISH);

        TrainingRecommendation recommendation = engine.recommend(TrainingMetrics.empty(DAY));

        assertEquals(ReadinessLevel.UNKNOWN, recommendation.readiness());
        assertFalse(recommendation.restDay());
        SessionSuggestion session = recommendation.primarySession();
        assertNotNull(session);
        assertEquals(Sport.RUNNING, session.sport());
        RunningDose baseline = (RunningDose) session.baselineDose();
        RunningDose adjusted = (RunningDose) session.dose();
        assertEquals(45, baseline.durationMinutes());
        assertEquals(25, adjusted.durationMinutes());
        assertEquals(Intensity.RECOVERY, adjusted.intensity());
        assertEquals(1, session.adjustmentReasons().size());
        AdjustmentReason reason = session.adjustmentReasons().get(0);
        assertEquals(AdjustmentReasonCode.UNKNOWN_READINESS_CONSERVATIVE_DOSE, reason.code());
        assertTrue(reason.explanation().contains("Unknown readiness"));
        assertTrue(reason.explanation().contains("conservative"));
    }

    private SessionSuggestion sessionFor(
            RecommendationEngine engine, LocalDate date, Sport expectedSport) {
        TrainingRecommendation recommendation = engine.recommend(lowMetrics(date));
        assertEquals(ReadinessLevel.LOW, recommendation.readiness());
        assertFalse(recommendation.restDay());
        SessionSuggestion session = recommendation.primarySession();
        assertNotNull(session);
        assertEquals(expectedSport, session.sport());
        assertEquals(1, session.adjustmentReasons().size());
        assertEquals(AdjustmentReasonCode.LOW_READINESS_REDUCED_DOSE,
                session.adjustmentReasons().get(0).code());
        return session;
    }

    private TrainingMetrics metricsWithRunalyzeReadiness(LocalDate date, double readiness) {
        return new TrainingMetrics(
                date,
                new SleepMetrics(date, 8.0, 90.0),
                new HrvMetrics(date, 70.0, 60.0),
                new TrainingLoadMetrics(date, 85.0, 77.0, 8.0, 0.95),
                List.of(),
                readiness);
    }

    private TrainingMetrics lowMetrics(LocalDate date) {
        return new TrainingMetrics(
                date,
                new SleepMetrics(date, 5.0, 35.0),
                new HrvMetrics(date, 45.0, 60.0),
                new TrainingLoadMetrics(date, 80.0, 100.0, -20.0, 1.6),
                List.of(new ActivitySummary(1L, date.minusDays(1), "running", 30, 5.0, null)));
    }

    private TrainingMetrics moderateMetrics(LocalDate date) {
        return new TrainingMetrics(
                date,
                new SleepMetrics(date, 7.0, 65.0),
                new HrvMetrics(date, 57.6, 60.0),
                new TrainingLoadMetrics(date, 70.0, 75.0, -5.0, 1.05),
                List.of());
    }

    private TrainingMetrics highMetrics(LocalDate date) {
        return new TrainingMetrics(
                date,
                new SleepMetrics(date, 8.0, 90.0),
                new HrvMetrics(date, 70.0, 60.0),
                new TrainingLoadMetrics(date, 85.0, 77.0, 8.0, 0.95),
                List.of());
    }
}
