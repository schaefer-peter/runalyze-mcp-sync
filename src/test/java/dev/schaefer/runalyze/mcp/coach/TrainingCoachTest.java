package dev.schaefer.runalyze.mcp.coach;

import dev.schaefer.runalyze.mcp.config.CoachDataDirectory;
import dev.schaefer.runalyze.mcp.domain.HealthIssue;
import dev.schaefer.runalyze.mcp.domain.HrvMetrics;
import dev.schaefer.runalyze.mcp.domain.MetricGroup;
import dev.schaefer.runalyze.mcp.domain.ReadinessLevel;
import dev.schaefer.runalyze.mcp.domain.ReadinessSource;
import dev.schaefer.runalyze.mcp.domain.ScheduleExceptionEntry;
import dev.schaefer.runalyze.mcp.domain.ScheduleExceptionOutcome;
import dev.schaefer.runalyze.mcp.domain.SleepMetrics;
import dev.schaefer.runalyze.mcp.domain.Sport;
import dev.schaefer.runalyze.mcp.domain.TrainingMetrics;
import dev.schaefer.runalyze.mcp.domain.TrainingRecommendation;
import dev.schaefer.runalyze.mcp.mcp.McpClientException;
import dev.schaefer.runalyze.mcp.storage.JsonScheduleExceptionStore;
import dev.schaefer.runalyze.mcp.storage.LatestRecommendationStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TrainingCoachTest {

    private static final ZoneId BERLIN = ZoneId.of("Europe/Berlin");
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-29T23:30:00Z"), ZoneId.of("UTC"));

    @TempDir
    Path tempDir;

    @Test
    void loadsMetricsForTodayInConfiguredTimezoneAndPersistsRecommendation() {
        AtomicReference<LocalDate> requestedDate = new AtomicReference<>();
        MetricsProvider provider = date -> {
            requestedDate.set(date);
            return completeMetrics(date);
        };
        LatestRecommendationStore store = newStore();
        TrainingCoach coach = new TrainingCoach(
                provider, TestEngines.engine(), CLOCK, BERLIN, store, newExceptionStore());

        TrainingRecommendation recommendation = coach.generateDailyRecommendation();

        assertEquals(LocalDate.of(2026, 12, 30), requestedDate.get());
        assertEquals(requestedDate.get(), recommendation.date());
        assertEquals(ReadinessLevel.HIGH, recommendation.readiness());
        assertEquals(Optional.of(recommendation), coach.latestRecommendation());
        assertEquals(Optional.of(recommendation), newStore().loadLatest());
    }

    @Test
    void preservesActiveHealthIssuesWhenStampingGeneratedAt() {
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
        MetricsProvider provider = date -> new TrainingMetrics(
                date,
                new SleepMetrics(date, 8.0, 90.0),
                new HrvMetrics(date, 70.0, 60.0),
                null,
                List.of(),
                null,
                null,
                null,
                healthIssues);
        LatestRecommendationStore store = newStore();
        TrainingCoach coach = new TrainingCoach(
                provider, TestEngines.engine(), CLOCK, BERLIN, store, newExceptionStore());

        TrainingRecommendation recommendation = coach.generateDailyRecommendation();

        assertEquals(healthIssues, recommendation.activeHealthIssues());
        assertTrue(recommendation.restDay());
        assertEquals(CLOCK.instant(), recommendation.generatedAt());
        assertEquals(healthIssues, newStore().loadLatest().orElseThrow().activeHealthIssues());
    }

    @Test
    void appliesStoredScheduleExceptionForTodayWhenGeneratingRecommendation() {
        JsonScheduleExceptionStore exceptionStore = newExceptionStore();
        exceptionStore.save(ScheduleExceptionEntry.skip(LocalDate.of(2026, 12, 30)));
        LatestRecommendationStore store = newStore();
        MetricsProvider provider = date -> completeMetrics(date);
        TrainingCoach coach = new TrainingCoach(
                provider, TestEngines.engine(), CLOCK, BERLIN, store, exceptionStore);

        TrainingRecommendation recommendation = coach.generateDailyRecommendation();

        assertNull(recommendation.primarySession());
        assertNotNull(recommendation.scheduleDeviation());
        assertEquals(ScheduleExceptionOutcome.SKIP, recommendation.scheduleDeviation().outcome());
        assertEquals(Sport.KETTLEBELL, recommendation.scheduleDeviation().sourceSport());
        assertEquals(Optional.of(recommendation), newStore().loadLatest());
    }

    @Test
    void preventsPublicationAndKeepsStoredRecommendationWhenRequiredMetricsAreMissing() {
        LatestRecommendationStore store = newStore();
        TrainingRecommendation previous = previousRecommendation();
        store.save(previous);
        MetricsProvider provider = date -> TrainingMetrics.empty(date);
        TrainingCoach coach = new TrainingCoach(
                provider, TestEngines.engine(), CLOCK, BERLIN, store, newExceptionStore());

        MissingRequiredMetricsException exception = assertThrows(
                MissingRequiredMetricsException.class, coach::generateDailyRecommendation);

        assertEquals(List.of(MetricGroup.SLEEP, MetricGroup.HRV), exception.missingMetrics());
        assertEquals(Optional.of(previous), coach.latestRecommendation());
    }

    @Test
    void propagatesIntegrationFailureAndKeepsStoredRecommendation() {
        LatestRecommendationStore store = newStore();
        TrainingRecommendation previous = previousRecommendation();
        store.save(previous);
        MetricsProvider provider = date -> {
            throw new McpClientException("Runalyze MCP tool 'get_sleep_summary' returned an error");
        };
        TrainingCoach coach = new TrainingCoach(
                provider, TestEngines.engine(), CLOCK, BERLIN, store, newExceptionStore());

        McpClientException exception = assertThrows(
                McpClientException.class, coach::generateDailyRecommendation);

        assertEquals("Runalyze MCP tool 'get_sleep_summary' returned an error", exception.getMessage());
        assertEquals(Optional.of(previous), coach.latestRecommendation());
        assertTrue(store.loadLatest().isPresent());
    }

    private LatestRecommendationStore newStore() {
        return new LatestRecommendationStore(new CoachDataDirectory(tempDir));
    }

    private JsonScheduleExceptionStore newExceptionStore() {
        return new JsonScheduleExceptionStore(new CoachDataDirectory(tempDir));
    }

    private TrainingRecommendation previousRecommendation() {
        return new TrainingRecommendation(
                LocalDate.of(2026, 12, 29),
                ReadinessLevel.MODERATE,
                70,
                ReadinessSource.APP_FORMULA,
                false,
                "Previous recommendation",
                List.of("Previous rationale"),
                List.of(),
                List.of(),
                List.of(),
                null,
                null,
                null,
                List.of(),
                Instant.parse("2026-12-29T06:00:00Z"));
    }

    private TrainingMetrics completeMetrics(LocalDate date) {
        return new TrainingMetrics(
                date,
                new SleepMetrics(date, 8.0, 90.0),
                new HrvMetrics(date, 70.0, 60.0),
                null,
                List.of());
    }
}
