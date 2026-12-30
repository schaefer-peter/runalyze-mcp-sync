package dev.schaefer.runalyze.mcp.coach;

import dev.schaefer.runalyze.mcp.config.CoachDataDirectory;
import dev.schaefer.runalyze.mcp.config.CoachScheduleConfig;
import dev.schaefer.runalyze.mcp.config.DoseAdjustmentConfig;
import dev.schaefer.runalyze.mcp.config.LowReadinessAction;
import dev.schaefer.runalyze.mcp.config.ReadinessConfig;
import dev.schaefer.runalyze.mcp.config.WeeklyRhythm;
import dev.schaefer.runalyze.mcp.domain.HrvMetrics;
import dev.schaefer.runalyze.mcp.domain.MetricGroup;
import dev.schaefer.runalyze.mcp.domain.ReadinessLevel;
import dev.schaefer.runalyze.mcp.domain.ReadinessSource;
import dev.schaefer.runalyze.mcp.domain.SleepMetrics;
import dev.schaefer.runalyze.mcp.domain.TrainingLoadMetrics;
import dev.schaefer.runalyze.mcp.domain.TrainingMetrics;
import dev.schaefer.runalyze.mcp.domain.TrainingRecommendation;
import dev.schaefer.runalyze.mcp.mcp.McpClientException;
import dev.schaefer.runalyze.mcp.storage.JsonScheduleExceptionStore;
import dev.schaefer.runalyze.mcp.storage.LatestRecommendationStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TrainingSchedulerTest {

    private static final ZoneId BERLIN = ZoneId.of("Europe/Berlin");
    private static final LocalDate DAY = LocalDate.of(2026, 12, 29);
    private static final LocalDate PREVIOUS_DAY = LocalDate.of(2026, 12, 28);

    @TempDir
    Path tempDir;

    private MutableClock clock;
    private LatestRecommendationStore recommendationStore;
    private JsonScheduleExceptionStore exceptionStore;
    private AtomicInteger providerCalls;
    private AtomicReference<Supplier<TrainingMetrics>> metricsSupplier;
    private AtomicReference<LocalDate> requestedDate;
    private TrainingCoach coach;
    private TrainingScheduler scheduler;

    @BeforeEach
    void setUp() {
        clock = new MutableClock(berlinInstant(6, 0), BERLIN);
        recommendationStore = new LatestRecommendationStore(new CoachDataDirectory(tempDir));
        exceptionStore = new JsonScheduleExceptionStore(new CoachDataDirectory(tempDir));
        providerCalls = new AtomicInteger();
        requestedDate = new AtomicReference<>();
        metricsSupplier = new AtomicReference<>(() -> TrainingMetrics.empty(DAY));
        MetricsProvider provider = date -> {
            providerCalls.incrementAndGet();
            requestedDate.set(date);
            return metricsSupplier.get().get();
        };
        RecommendationEngine engine = TestEngines.engine(
                ReadinessConfig.defaults(),
                WeeklyRhythm.defaults(),
                new DoseAdjustmentConfig(LowReadinessAction.REDUCE),
                clock);
        coach = new TrainingCoach(
                provider, engine, clock, BERLIN, recommendationStore, exceptionStore);
        scheduler = new TrainingScheduler(coach, clock, BERLIN, CoachScheduleConfig.defaults());
    }

    @Test
    void retriesAtConfiguredTimesInConfiguredTimezoneUntilRequiredDataIsAvailableThenStops() {
        metricsSupplier.set(() -> sleepOnly(DAY));

        scheduler.runDailySchedule();
        assertEquals(1, providerCalls.get());
        assertEquals(DAY, requestedDate.get());
        assertTrue(coach.latestRecommendation().isEmpty());

        advanceTo(6, 29);
        scheduler.processScheduledRetries();
        assertEquals(1, providerCalls.get());

        advanceTo(6, 30);
        scheduler.processScheduledRetries();
        assertEquals(2, providerCalls.get());
        assertTrue(coach.latestRecommendation().isEmpty());

        metricsSupplier.set(() -> complete(DAY));
        advanceTo(7, 0);
        scheduler.processScheduledRetries();
        assertEquals(3, providerCalls.get());
        TrainingRecommendation published = coach.latestRecommendation().orElseThrow();
        assertEquals(DAY, published.date());

        advanceTo(7, 30);
        scheduler.processScheduledRetries();
        advanceTo(8, 0);
        scheduler.processScheduledRetries();
        assertEquals(3, providerCalls.get());
        assertEquals(Optional.of(published), coach.latestRecommendation());
    }

    @Test
    void stopsRetryingAfterDeadlineAndKeepsPreviousRecommendationWithOriginalDate() {
        TrainingRecommendation previous = previousRecommendation();
        recommendationStore.save(previous);
        metricsSupplier.set(() -> sleepOnly(DAY));

        scheduler.runDailySchedule();
        advanceTo(6, 30);
        scheduler.processScheduledRetries();
        advanceTo(7, 0);
        scheduler.processScheduledRetries();
        advanceTo(7, 30);
        scheduler.processScheduledRetries();
        assertEquals(4, providerCalls.get());

        advanceTo(8, 1);
        scheduler.processScheduledRetries();
        advanceTo(9, 0);
        scheduler.processScheduledRetries();

        assertEquals(4, providerCalls.get());
        assertEquals(Optional.of(previous), coach.latestRecommendation());
        assertEquals(PREVIOUS_DAY, recommendationStore.loadLatest().orElseThrow().date());
    }

    @Test
    void retriesAtConfiguredDeadlineEvenWithSubSecondClockPrecision() {
        scheduler = new TrainingScheduler(
                coach,
                clock,
                BERLIN,
                CoachScheduleConfig.parse("0 0 6 * * ?", "08:00", "08:00"));
        metricsSupplier.set(() -> sleepOnly(DAY));
        scheduler.runDailySchedule();

        metricsSupplier.set(() -> complete(DAY));
        clock.advanceTo(berlinInstant(8, 0).plusMillis(500));
        scheduler.processScheduledRetries();

        assertEquals(2, providerCalls.get());
        assertEquals(DAY, coach.latestRecommendation().orElseThrow().date());
    }

    @Test
    void publishesAtDeadlineRetryTimeAndStopsAfterDeadline() {
        scheduler = new TrainingScheduler(
                coach,
                clock,
                BERLIN,
                CoachScheduleConfig.parse("0 0 6 * * ?", "08:00", "08:00"));
        metricsSupplier.set(() -> sleepOnly(DAY));
        scheduler.runDailySchedule();

        metricsSupplier.set(() -> complete(DAY));
        advanceTo(8, 0);
        scheduler.processScheduledRetries();

        assertEquals(2, providerCalls.get());
        assertEquals(DAY, coach.latestRecommendation().orElseThrow().date());

        advanceTo(8, 1);
        scheduler.processScheduledRetries();
        assertEquals(2, providerCalls.get());
    }

    @Test
    void doesNotRetryAfterIntegrationFailureBecauseRequiredMetricsAreNotMissing() {
        metricsSupplier.set(() -> {
            throw new McpClientException("Runalyze MCP tool 'get_sleep_summary' returned an error");
        });

        assertDoesNotThrow(() -> scheduler.runDailySchedule());
        assertEquals(1, providerCalls.get());

        metricsSupplier.set(() -> complete(DAY));
        advanceTo(6, 30);
        scheduler.processScheduledRetries();
        advanceTo(7, 0);
        scheduler.processScheduledRetries();

        assertEquals(1, providerCalls.get());
        assertTrue(coach.latestRecommendation().isEmpty());
    }

    @Test
    void stopsRetryingWhenARetryAttemptFailsWithIntegrationFailure() {
        metricsSupplier.set(() -> sleepOnly(DAY));
        scheduler.runDailySchedule();

        metricsSupplier.set(() -> {
            throw new McpClientException("Runalyze MCP tool 'get_hrv_trend' returned an error");
        });
        advanceTo(6, 30);
        assertDoesNotThrow(() -> scheduler.processScheduledRetries());
        assertEquals(2, providerCalls.get());

        metricsSupplier.set(() -> complete(DAY));
        advanceTo(7, 0);
        scheduler.processScheduledRetries();
        assertEquals(2, providerCalls.get());
        assertTrue(coach.latestRecommendation().isEmpty());
    }

    @Test
    void publishesWhenOnlyOptionalMetricGroupsAreMissingWithoutRetrying() {
        TrainingMetrics missingOptional = new TrainingMetrics(
                DAY,
                new SleepMetrics(DAY, 8.0, 90.0),
                new HrvMetrics(DAY, 70.0, 60.0),
                null,
                List.of());
        metricsSupplier.set(() -> missingOptional);

        scheduler.runDailySchedule();
        advanceTo(6, 30);
        scheduler.processScheduledRetries();

        assertEquals(1, providerCalls.get());
        TrainingRecommendation published = coach.latestRecommendation().orElseThrow();
        assertEquals(DAY, published.date());
        assertTrue(published.missingMetrics().contains(MetricGroup.TRAINING_LOAD));
        assertTrue(published.missingMetrics().contains(MetricGroup.ACTIVITIES));
    }

    @Test
    void followsConfiguredRequiredMetricGroups() {
        ReadinessConfig requiredSleepAndLoad = new ReadinessConfig(
                0.30, 0.35, 0.35, 0.10, 0.10,
                80, 55, 10.0, 90, 100.0, 4,
                List.of(MetricGroup.SLEEP, MetricGroup.TRAINING_LOAD));
        MetricsProvider provider = date -> {
            providerCalls.incrementAndGet();
            return new TrainingMetrics(
                    date,
                    new SleepMetrics(date, 8.0, 90.0),
                    new HrvMetrics(date, 70.0, 60.0),
                    null,
                    List.of());
        };
        RecommendationEngine engine = TestEngines.engine(
                requiredSleepAndLoad,
                WeeklyRhythm.defaults(),
                new DoseAdjustmentConfig(LowReadinessAction.REDUCE),
                clock);
        TrainingCoach configuredCoach = new TrainingCoach(
                provider, engine, clock, BERLIN, recommendationStore, exceptionStore);
        TrainingScheduler configuredScheduler =
                new TrainingScheduler(configuredCoach, clock, BERLIN, CoachScheduleConfig.defaults());

        configuredScheduler.runDailySchedule();
        assertEquals(1, providerCalls.get());
        assertTrue(configuredCoach.latestRecommendation().isEmpty());

        advanceTo(6, 30);
        configuredScheduler.processScheduledRetries();
        assertEquals(2, providerCalls.get());
        assertTrue(configuredCoach.latestRecommendation().isEmpty());
    }

    private void advanceTo(int hour, int minute) {
        clock.advanceTo(berlinInstant(hour, minute));
    }

    private Instant berlinInstant(int hour, int minute) {
        return ZonedDateTime.of(DAY, LocalTime.of(hour, minute), BERLIN).toInstant();
    }

    private TrainingMetrics sleepOnly(LocalDate date) {
        return new TrainingMetrics(
                date,
                new SleepMetrics(date, 8.0, 90.0),
                null,
                null,
                List.of());
    }

    private TrainingMetrics complete(LocalDate date) {
        return new TrainingMetrics(
                date,
                new SleepMetrics(date, 8.0, 90.0),
                new HrvMetrics(date, 70.0, 60.0),
                new TrainingLoadMetrics(date, 60.0, 55.0, 5.0, 1.05),
                List.of());
    }

    private TrainingRecommendation previousRecommendation() {
        return new TrainingRecommendation(
                PREVIOUS_DAY,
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
                Instant.parse("2026-12-28T06:00:00Z"));
    }
}
