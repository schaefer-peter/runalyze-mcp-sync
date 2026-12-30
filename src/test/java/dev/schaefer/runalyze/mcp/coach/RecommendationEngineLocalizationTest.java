package dev.schaefer.runalyze.mcp.coach;

import dev.schaefer.runalyze.mcp.config.CoachLanguage;
import dev.schaefer.runalyze.mcp.config.DoseAdjustmentConfig;
import dev.schaefer.runalyze.mcp.config.LowReadinessAction;
import dev.schaefer.runalyze.mcp.config.ReadinessConfig;
import dev.schaefer.runalyze.mcp.config.WeeklyRhythm;
import dev.schaefer.runalyze.mcp.domain.ActivitySummary;
import dev.schaefer.runalyze.mcp.domain.AdjustmentReasonCode;
import dev.schaefer.runalyze.mcp.domain.HealthIssue;
import dev.schaefer.runalyze.mcp.domain.HrvMetrics;
import dev.schaefer.runalyze.mcp.domain.Intensity;
import dev.schaefer.runalyze.mcp.domain.ReadinessLevel;
import dev.schaefer.runalyze.mcp.domain.ScheduleExceptionEntry;
import dev.schaefer.runalyze.mcp.domain.SleepMetrics;
import dev.schaefer.runalyze.mcp.domain.Sport;
import dev.schaefer.runalyze.mcp.domain.TrainingLoadMetrics;
import dev.schaefer.runalyze.mcp.domain.TrainingMetrics;
import dev.schaefer.runalyze.mcp.domain.TrainingRecommendation;
import org.junit.jupiter.api.Test;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RecommendationEngineLocalizationTest {

    private static final LocalDate TUESDAY = LocalDate.of(2026, 12, 29);

    @Test
    void defaultEngineProducesGermanTextWhileApiEnumsRemainEnglish() {
        RecommendationEngine engine = TestEngines.engine();

        TrainingRecommendation recommendation = engine.recommend(moderateMetrics(TUESDAY));

        assertEquals(ReadinessLevel.MODERATE, recommendation.readiness());
        assertEquals(Sport.RUNNING, recommendation.primarySession().sport());
        assertEquals(Intensity.EASY, recommendation.primarySession().dose().intensity());
        assertTrue(recommendation.summary().contains("Solide Bereitschaft"),
                () -> "summary=" + recommendation.summary());
        assertTrue(recommendation.rationale().contains("Wochenrhythmus: Laufen am Dienstag."),
                () -> "rationale=" + recommendation.rationale());
        assertTrue(recommendation.rationale().stream()
                .anyMatch(reason -> reason.contains("vorläufige Standard-Baseline")));
        assertTrue(recommendation.components().get(0).assessment().contains("Schlaf:"),
                () -> "assessment=" + recommendation.components().get(0).assessment());
        assertEquals("Aerober Grundlagenlauf", recommendation.primarySession().title());
        assertTrue(recommendation.primarySession().description().contains("Zone-2-Lauf"));
    }

    @Test
    void englishLanguageProducesEnglishText() {
        RecommendationEngine engine = englishEngine();

        TrainingRecommendation recommendation = engine.recommend(moderateMetrics(TUESDAY));

        assertTrue(recommendation.summary().contains("Solid readiness"));
        assertTrue(recommendation.rationale().contains("Weekly rhythm: RUNNING on TUESDAY."));
        assertTrue(recommendation.rationale().stream().anyMatch(reason -> reason.contains("provisional")));
        assertTrue(recommendation.components().get(0).assessment().contains("Sleep:"));
        assertEquals("Aerobic base run", recommendation.primarySession().title());
        assertTrue(recommendation.primarySession().description().contains("zone 2"));
    }

    @Test
    void restDayTextsAreLocalizedInBothLanguages() {
        WeeklyRhythm restTuesday = WeeklyRhythm.parse(Map.of(DayOfWeek.TUESDAY, "rest"));
        RecommendationEngine german = TestEngines.engine(
                ReadinessConfig.defaults(), restTuesday,
                DoseAdjustmentConfig.defaults(), CoachLanguage.GERMAN);
        RecommendationEngine english = TestEngines.engine(
                ReadinessConfig.defaults(), restTuesday,
                DoseAdjustmentConfig.defaults(), CoachLanguage.ENGLISH);

        TrainingRecommendation germanRecommendation = german.recommend(moderateMetrics(TUESDAY));
        TrainingRecommendation englishRecommendation = english.recommend(moderateMetrics(TUESDAY));

        assertTrue(germanRecommendation.summary().startsWith("Ruhetag"),
                () -> "summary=" + germanRecommendation.summary());
        assertTrue(germanRecommendation.rationale()
                .contains("Wochenrhythmus: Ruhetag am Dienstag; keine Trainingseinheit geplant."));
        assertTrue(englishRecommendation.summary().startsWith("Rest day"));
        assertTrue(englishRecommendation.rationale()
                .contains("Weekly rhythm: rest day on TUESDAY; no training session scheduled."));
    }

    @Test
    void healthRestDayTextsAreLocalizedInBothLanguages() {
        TrainingMetrics base = moderateMetrics(TUESDAY);
        List<HealthIssue> healthIssues = List.of(new HealthIssue(
                42L,
                "illness",
                "Krankheit",
                "Erkältung",
                null,
                null,
                LocalDate.of(2026, 12, 20),
                null,
                true));
        TrainingMetrics metrics = new TrainingMetrics(
                base.date(),
                base.sleep(),
                base.hrv(),
                base.load(),
                base.recentActivities(),
                base.runalyzeReadiness(),
                base.sleepHistory(),
                base.hrvHistory(),
                healthIssues);
        RecommendationEngine german = TestEngines.engine(ReadinessConfig.defaults(), CoachLanguage.GERMAN);
        RecommendationEngine english = TestEngines.engine(ReadinessConfig.defaults(), CoachLanguage.ENGLISH);

        TrainingRecommendation germanRecommendation = german.recommend(metrics);
        TrainingRecommendation englishRecommendation = english.recommend(metrics);

        assertTrue(germanRecommendation.summary().startsWith("Aktive Krankheit oder Verletzung"));
        assertTrue(germanRecommendation.rationale().contains(
                "Aktive Krankheit oder Verletzung: heute kein Training."));
        assertTrue(germanRecommendation.rationale().contains("Krankheit: Erkältung (seit 2026-12-20)."));
        assertTrue(englishRecommendation.summary().startsWith("Active health issue"));
        assertTrue(englishRecommendation.rationale().contains("Active health issue: no training today."));
        assertTrue(englishRecommendation.rationale().contains(
                "Krankheit: Erkältung (since 2026-12-20)."));
    }

    @Test
    void adjustmentReasonsAndOmissionTextsAreLocalizedInBothLanguages() {
        RecommendationEngine german = TestEngines.engine(
                ReadinessConfig.defaults(), WeeklyRhythm.defaults(),
                new DoseAdjustmentConfig(LowReadinessAction.REDUCE), CoachLanguage.GERMAN);
        RecommendationEngine english = TestEngines.engine(
                ReadinessConfig.defaults(), WeeklyRhythm.defaults(),
                new DoseAdjustmentConfig(LowReadinessAction.REDUCE), CoachLanguage.ENGLISH);
        RecommendationEngine germanOmit = TestEngines.engine(
                ReadinessConfig.defaults(), WeeklyRhythm.defaults(),
                new DoseAdjustmentConfig(LowReadinessAction.OMIT), CoachLanguage.GERMAN);
        RecommendationEngine englishOmit = TestEngines.engine(
                ReadinessConfig.defaults(), WeeklyRhythm.defaults(),
                new DoseAdjustmentConfig(LowReadinessAction.OMIT), CoachLanguage.ENGLISH);

        TrainingRecommendation reducedDe = german.recommend(lowMetrics(TUESDAY));
        TrainingRecommendation reducedEn = english.recommend(lowMetrics(TUESDAY));
        TrainingRecommendation omittedDe = germanOmit.recommend(lowMetrics(TUESDAY));
        TrainingRecommendation omittedEn = englishOmit.recommend(lowMetrics(TUESDAY));

        assertEquals(AdjustmentReasonCode.LOW_READINESS_REDUCED_DOSE,
                reducedDe.primarySession().adjustmentReasons().get(0).code());
        assertTrue(reducedDe.primarySession().adjustmentReasons().get(0).explanation()
                .contains("Geringe Bereitschaft"));
        assertTrue(reducedDe.primarySession().adjustmentReasons().get(0).explanation()
                .contains("Laufen"));
        assertTrue(reducedEn.primarySession().adjustmentReasons().get(0).explanation()
                .contains("Low readiness"));
        assertTrue(reducedEn.primarySession().adjustmentReasons().get(0).explanation()
                .contains("RUNNING"));
        assertTrue(omittedDe.omittedSession().adjustmentReasons().get(0).explanation()
                .contains("ausgelassen"));
        assertTrue(omittedDe.summary().contains("ausgelassen"));
        assertTrue(omittedEn.omittedSession().adjustmentReasons().get(0).explanation()
                .contains("omitted"));
        assertTrue(omittedEn.summary().contains("omitted"));
    }

    @Test
    void scheduleExceptionTextsAreLocalizedInBothLanguages() {
        List<ScheduleExceptionEntry> exceptions = List.of(ScheduleExceptionEntry.skip(TUESDAY));
        RecommendationEngine german = TestEngines.engine(
                ReadinessConfig.defaults(), WeeklyRhythm.defaults(),
                DoseAdjustmentConfig.defaults(), CoachLanguage.GERMAN);
        RecommendationEngine english = englishEngine();

        TrainingRecommendation germanRecommendation = german.recommend(moderateMetrics(TUESDAY), exceptions);
        TrainingRecommendation englishRecommendation = english.recommend(moderateMetrics(TUESDAY), exceptions);

        assertTrue(germanRecommendation.summary().contains("ausgelassen"));
        assertTrue(germanRecommendation.scheduleDeviation().explanation()
                .contains("Terminausnahme"));
        assertTrue(germanRecommendation.scheduleDeviation().explanation().contains("Laufen"));
        assertTrue(englishRecommendation.summary().contains("skipped"));
        assertTrue(englishRecommendation.scheduleDeviation().explanation()
                .contains("skipped the RUNNING session"));
    }

    @Test
    void includesLocalizedMedicalDisclaimerInBothLanguages() {
        RecommendationEngine german = TestEngines.engine();
        RecommendationEngine english = englishEngine();

        TrainingRecommendation germanRecommendation = german.recommend(moderateMetrics(TUESDAY));
        TrainingRecommendation englishRecommendation = english.recommend(moderateMetrics(TUESDAY));

        assertTrue(germanRecommendation.rationale().contains(
                "Diese Trainingsempfehlung ist keine medizinische Beratung."));
        assertTrue(englishRecommendation.rationale().contains(
                "This training guidance is not medical advice."));
    }

    @Test
    void moveSourceMoveTargetAndSubstituteTextsAreLocalizedInBothLanguages() {
        LocalDate wednesday = TUESDAY.plusDays(1);
        WeeklyRhythm rhythmWithRestWednesday = WeeklyRhythm.parse(Map.of(
                DayOfWeek.TUESDAY, "running",
                DayOfWeek.WEDNESDAY, "rest"));
        RecommendationEngine german = TestEngines.engine(
                ReadinessConfig.defaults(), rhythmWithRestWednesday,
                DoseAdjustmentConfig.defaults(), CoachLanguage.GERMAN);
        RecommendationEngine english = TestEngines.engine(
                ReadinessConfig.defaults(), rhythmWithRestWednesday,
                DoseAdjustmentConfig.defaults(), CoachLanguage.ENGLISH);
        List<ScheduleExceptionEntry> move = List.of(
                ScheduleExceptionEntry.move(TUESDAY, wednesday));

        TrainingRecommendation moveSourceDe = german.recommend(
                moderateMetrics(TUESDAY), move);
        TrainingRecommendation moveSourceEn = english.recommend(
                moderateMetrics(TUESDAY), move);
        TrainingRecommendation moveTargetDe = german.recommend(
                moderateMetrics(wednesday), move);
        TrainingRecommendation moveTargetEn = english.recommend(
                moderateMetrics(wednesday), move);

        assertEquals("Terminausnahme: Die heutige Laufen-Einheit wird auf 2026-12-30 verschoben; "
                + "kein Nachholtraining geplant.", moveSourceDe.summary());
        assertEquals("Schedule exception: today's RUNNING session is moved to 2026-12-30; "
                + "no catch-up session is planned.", moveSourceEn.summary());
        assertEquals("Terminausnahme: Die vom 2026-12-29 verschobene Laufen-Einheit ist heute geplant.",
                moveTargetDe.summary());
        assertEquals("Schedule exception: RUNNING session moved from 2026-12-29 is scheduled today.",
                moveTargetEn.summary());

        List<ScheduleExceptionEntry> substitute = List.of(
                ScheduleExceptionEntry.substitute(TUESDAY, Sport.YOGA));
        TrainingRecommendation substituteDe = german.recommend(
                moderateMetrics(TUESDAY), substitute);
        TrainingRecommendation substituteEn = english.recommend(
                moderateMetrics(TUESDAY), substitute);

        assertEquals("Terminausnahme: Die heutige Laufen-Einheit wird durch Yoga ersetzt.",
                substituteDe.summary());
        assertEquals("Schedule exception: today's RUNNING session is substituted with YOGA.",
                substituteEn.summary());
    }

    @Test
    void unsupportedLanguageFallsBackToEnglishText() {
        RecommendationEngine engine = TestEngines.engine(
                ReadinessConfig.defaults(), WeeklyRhythm.defaults(),
                DoseAdjustmentConfig.defaults(),
                CoachLanguage.resolve("fr"));

        TrainingRecommendation recommendation = engine.recommend(moderateMetrics(TUESDAY));

        assertTrue(recommendation.summary().contains("Solid readiness"));
        assertTrue(recommendation.rationale().contains("Weekly rhythm: RUNNING on TUESDAY."));
    }

    private RecommendationEngine englishEngine() {
        return TestEngines.engine(
                ReadinessConfig.defaults(), WeeklyRhythm.defaults(),
                DoseAdjustmentConfig.defaults(), CoachLanguage.ENGLISH);
    }

    private TrainingMetrics moderateMetrics(LocalDate date) {
        return new TrainingMetrics(
                date,
                new SleepMetrics(date, 7.0, 65.0),
                new HrvMetrics(date, 57.6, 60.0),
                new TrainingLoadMetrics(date, 70.0, 75.0, -5.0, 1.05),
                List.of(new ActivitySummary(1L, date.minusDays(1), "running", 30, 5.0, null)));
    }

    private TrainingMetrics lowMetrics(LocalDate date) {
        return new TrainingMetrics(
                date,
                new SleepMetrics(date, 5.0, 35.0),
                new HrvMetrics(date, 45.0, 60.0),
                new TrainingLoadMetrics(date, 80.0, 100.0, -20.0, 1.6),
                List.of(new ActivitySummary(1L, date.minusDays(1), "running", 30, 5.0, null)),
                20.0);
    }
}
