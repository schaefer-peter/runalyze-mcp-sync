package dev.schaefer.runalyze.mcp.storage;

import dev.schaefer.runalyze.mcp.config.CoachDataDirectory;

import dev.schaefer.runalyze.mcp.domain.AdjustmentReason;
import dev.schaefer.runalyze.mcp.domain.AdjustmentReasonCode;
import dev.schaefer.runalyze.mcp.domain.BodyweightDose;
import dev.schaefer.runalyze.mcp.domain.Intensity;
import dev.schaefer.runalyze.mcp.domain.KettlebellDose;
import dev.schaefer.runalyze.mcp.domain.MetricGroup;
import dev.schaefer.runalyze.mcp.domain.ReadinessComponent;
import dev.schaefer.runalyze.mcp.domain.ReadinessComponentType;
import dev.schaefer.runalyze.mcp.domain.ReadinessLevel;
import dev.schaefer.runalyze.mcp.domain.ReadinessSource;
import dev.schaefer.runalyze.mcp.domain.RunningDose;
import dev.schaefer.runalyze.mcp.domain.RunningWorkoutType;
import dev.schaefer.runalyze.mcp.domain.SessionOmission;
import dev.schaefer.runalyze.mcp.domain.SessionSuggestion;
import dev.schaefer.runalyze.mcp.domain.Sport;
import dev.schaefer.runalyze.mcp.domain.TrainingRecommendation;
import dev.schaefer.runalyze.mcp.domain.TrendAssessment;
import dev.schaefer.runalyze.mcp.domain.YogaDose;
import dev.schaefer.runalyze.mcp.domain.YogaFocus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LatestRecommendationStoreTest {

    private static final LocalDate DATE = LocalDate.of(2026, 12, 29);
    private static final Instant GENERATED_AT = Instant.parse("2026-12-29T06:00:00Z");

    @TempDir
    Path tempDir;

    @Test
    void returnsEmptyWhenNothingHasBeenStored() {
        LatestRecommendationStore store = new LatestRecommendationStore(new CoachDataDirectory(tempDir));

        assertTrue(store.loadLatest().isEmpty());
    }

    @Test
    void roundTripsTransparentAdjustedRecommendationWithPolymorphicDoses() {
        LatestRecommendationStore store = new LatestRecommendationStore(new CoachDataDirectory(tempDir));
        TrainingRecommendation recommendation = adjustedRecommendation();

        store.save(recommendation);

        assertEquals(Optional.of(recommendation), store.loadLatest());
        String json = readStoredJson().replaceAll("\\s+", "");
        assertTrue(json.contains("\"doseType\":\"RUNNING\""));
        assertTrue(json.contains("\"doseType\":\"KETTLEBELL\""));
        assertTrue(json.contains("\"doseType\":\"BODYWEIGHT\""));
        assertTrue(json.contains("\"doseType\":\"YOGA\""));
        assertTrue(json.contains("\"baselineDose\""));
        assertTrue(json.contains("\"adjustmentReasons\""));
        assertTrue(json.contains("LOW_READINESS_REDUCED_DOSE"));
    }

    @Test
    void roundTripsOmittedSession() {
        LatestRecommendationStore store = new LatestRecommendationStore(new CoachDataDirectory(tempDir));
        SessionOmission omission = new SessionOmission(
                Sport.YOGA,
                new YogaDose(25, Intensity.RECOVERY, YogaFocus.MOBILITY),
                List.of(new AdjustmentReason(
                        AdjustmentReasonCode.LOW_READINESS_OMITTED_SESSION,
                        "Low readiness: omitted the YOGA session (25 min).")));
        TrainingRecommendation recommendation = new TrainingRecommendation(
                DATE,
                ReadinessLevel.LOW,
                30,
                ReadinessSource.APP_FORMULA,
                false,
                "Low readiness: today's configured session is omitted.",
                List.of("Low readiness: omitted the YOGA session."),
                List.of(),
                List.of(new TrendAssessment(
                        ReadinessComponentType.SLEEP_TREND,
                        false,
                        0,
                        7,
                        4,
                        "Sleep trend unavailable.")),
                List.of(MetricGroup.ACTIVITIES),
                null,
                omission,
                null,
                List.of(),
                GENERATED_AT);

        store.save(recommendation);

        TrainingRecommendation loaded = store.loadLatest().orElseThrow();
        assertEquals(recommendation, loaded);
        assertEquals(omission, loaded.omittedSession());
        String json = readStoredJson().replaceAll("\\s+", "");
        assertTrue(json.contains("\"omittedSession\""));
        assertTrue(json.contains("\"doseType\":\"YOGA\""));
    }

    @Test
    void newStoreInstanceReadsPersistedRecommendation() {
        LatestRecommendationStore writer = new LatestRecommendationStore(new CoachDataDirectory(tempDir));
        TrainingRecommendation recommendation = adjustedRecommendation();
        writer.save(recommendation);

        LatestRecommendationStore reader = new LatestRecommendationStore(new CoachDataDirectory(tempDir));

        assertEquals(Optional.of(recommendation), reader.loadLatest());
    }

    @Test
    void replacesPreviousRecommendationAndLeavesNoTemporaryFiles() throws IOException {
        LatestRecommendationStore store = new LatestRecommendationStore(new CoachDataDirectory(tempDir));
        TrainingRecommendation first = adjustedRecommendation();
        TrainingRecommendation second = new TrainingRecommendation(
                DATE,
                ReadinessLevel.HIGH,
                90,
                ReadinessSource.APP_FORMULA,
                true,
                "Rest day per weekly rhythm.",
                List.of("Weekly rhythm: rest day."),
                List.of(),
                List.of(),
                List.of(),
                null,
                null,
                null,
                List.of(),
                GENERATED_AT.plusSeconds(3600));

        store.save(first);
        store.save(second);

        assertEquals(Optional.of(second), store.loadLatest());
        try (Stream<Path> files = Files.list(tempDir)) {
            List<Path> entries = files.toList();
            assertEquals(List.of(tempDir.resolve(LatestRecommendationStore.FILE_NAME)), entries);
        }
        assertFalse(Files.exists(tempDir.resolve(LatestRecommendationStore.FILE_NAME + ".tmp")));
    }

    @Test
    void rejectsCorruptedStoredJsonWithoutReturningInvalidRecommendation() throws IOException {
        Path target = tempDir.resolve(LatestRecommendationStore.FILE_NAME);
        Files.writeString(target, "{\"date\":\"not-a-date\"}");
        LatestRecommendationStore store = new LatestRecommendationStore(new CoachDataDirectory(tempDir));

        assertThrows(RecommendationStorageException.class, store::loadLatest);
    }

    private String readStoredJson() {
        try {
            return Files.readString(tempDir.resolve(LatestRecommendationStore.FILE_NAME));
        } catch (IOException e) {
            throw new AssertionError("Unable to read stored recommendation", e);
        }
    }

    private TrainingRecommendation adjustedRecommendation() {
        SessionSuggestion primary = new SessionSuggestion(
                Sport.RUNNING,
                "Aerobic base run",
                "Steady zone 2 run at a conversational pace.",
                new RunningDose(25, Intensity.RECOVERY, RunningWorkoutType.RECOVERY),
                new RunningDose(45, Intensity.EASY, RunningWorkoutType.AEROBIC_BASE),
                List.of(new AdjustmentReason(
                        AdjustmentReasonCode.LOW_READINESS_REDUCED_DOSE,
                        "Low readiness: reduced RUNNING dose from 45 min to 25 min.")));
        List<SessionSuggestion> optional = List.of(
                new SessionSuggestion(
                        Sport.KETTLEBELL,
                        "Kettlebell strength circuit",
                        "Swings and carries.",
                        new KettlebellDose(25, Intensity.MODERATE, 4, 240),
                        new KettlebellDose(25, Intensity.MODERATE, 4, 240),
                        List.of()),
                new SessionSuggestion(
                        Sport.BODYWEIGHT,
                        "Bodyweight core",
                        "Core stability.",
                        new BodyweightDose(15, Intensity.EASY, 3, 10),
                        new BodyweightDose(15, Intensity.EASY, 3, 10),
                        List.of()),
                new SessionSuggestion(
                        Sport.YOGA,
                        "Yoga and mobility",
                        "Gentle mobility.",
                        new YogaDose(20, Intensity.RECOVERY, YogaFocus.MOBILITY),
                        new YogaDose(25, Intensity.RECOVERY, YogaFocus.MOBILITY),
                        List.of(new AdjustmentReason(
                                AdjustmentReasonCode.UNKNOWN_READINESS_CONSERVATIVE_DOSE,
                                "Unknown readiness: conservative dose."))));
        return new TrainingRecommendation(
                DATE,
                ReadinessLevel.LOW,
                45,
                ReadinessSource.APP_FORMULA,
                false,
                "Low readiness: today's configured session is reduced.",
                List.of("Weekly rhythm: RUNNING on TUESDAY."),
                List.of(new ReadinessComponent(
                        ReadinessComponentType.SLEEP, 82.1, 0.30, 0.25, "Sleep: 7.4 h.")),
                List.of(new TrendAssessment(
                        ReadinessComponentType.SLEEP_TREND, true, 5, 7, 4, "Seven-day sleep trend.")),
                List.of(MetricGroup.TRAINING_LOAD),
                primary,
                null,
                null,
                optional,
                GENERATED_AT);
    }
}
