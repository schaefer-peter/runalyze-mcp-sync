package dev.schaefer.runalyze.mcp.coach;

import dev.schaefer.runalyze.mcp.config.CoachDataDirectory;
import dev.schaefer.runalyze.mcp.config.DoseAdjustmentConfig;
import dev.schaefer.runalyze.mcp.config.LowReadinessAction;
import dev.schaefer.runalyze.mcp.config.ReadinessConfig;
import dev.schaefer.runalyze.mcp.config.WeeklyRhythm;
import dev.schaefer.runalyze.mcp.domain.HrvMetrics;
import dev.schaefer.runalyze.mcp.domain.ReadinessLevel;
import dev.schaefer.runalyze.mcp.domain.ReadinessSource;
import dev.schaefer.runalyze.mcp.domain.SleepMetrics;
import dev.schaefer.runalyze.mcp.domain.TrainingMetrics;
import dev.schaefer.runalyze.mcp.domain.TrainingRecommendation;
import dev.schaefer.runalyze.mcp.storage.JsonScheduleExceptionStore;
import dev.schaefer.runalyze.mcp.storage.LatestRecommendationStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TrainingCoachPublicationTest {

    private static final ZoneId BERLIN = ZoneId.of("Europe/Berlin");
    private static final LocalDate DAY = LocalDate.of(2026, 12, 29);

    @TempDir
    Path tempDir;

    private LatestRecommendationStore store;
    private JsonScheduleExceptionStore exceptionStore;

    @BeforeEach
    void setUp() {
        store = new LatestRecommendationStore(new CoachDataDirectory(tempDir));
        exceptionStore = new JsonScheduleExceptionStore(new CoachDataDirectory(tempDir));
    }

    @Test
    void lateGenerationForEarlierDateCannotOverwriteNewerStoredRecommendation() {
        Instant newerGeneratedAt = berlinInstant(7, 0);
        TrainingRecommendation newer = storedRecommendation(DAY, newerGeneratedAt);
        store.save(newer);

        MutableClock clock = new MutableClock(berlinInstant(6, 0).minusSeconds(24 * 60 * 60), BERLIN);
        TrainingCoach coach = coachWithClock(clock);

        coach.generateDailyRecommendation();

        assertEquals(newer, store.loadLatest().orElseThrow());
    }

    @Test
    void olderSameDayGenerationCannotOverwriteNewerStoredRecommendation() {
        Instant newerGeneratedAt = berlinInstant(7, 0);
        TrainingRecommendation newer = storedRecommendation(DAY, newerGeneratedAt);
        store.save(newer);

        MutableClock clock = new MutableClock(berlinInstant(6, 0), BERLIN);
        TrainingCoach coach = coachWithClock(clock);

        coach.generateDailyRecommendation();

        assertEquals(newer, store.loadLatest().orElseThrow());
    }

    @Test
    void newerGenerationReplacesOlderStoredRecommendationForSameDay() {
        TrainingRecommendation older = storedRecommendation(DAY, berlinInstant(6, 0));
        store.save(older);

        MutableClock clock = new MutableClock(berlinInstant(7, 0), BERLIN);
        TrainingCoach coach = coachWithClock(clock);

        TrainingRecommendation generated = coach.generateDailyRecommendation();

        assertEquals(generated, store.loadLatest().orElseThrow());
        assertEquals(berlinInstant(7, 0), store.loadLatest().orElseThrow().generatedAt());
    }

    @Test
    void concurrentOlderRunFinishingAfterNewerRunCannotOverwriteNewerResult() {
        CountDownLatch olderStarted = new CountDownLatch(1);
        CountDownLatch releaseOlder = new CountDownLatch(1);
        AtomicInteger calls = new AtomicInteger();
        AtomicReference<TrainingRecommendation> olderResult = new AtomicReference<>();
        AtomicReference<Throwable> olderFailure = new AtomicReference<>();
        RecommendationGenerator generator = metrics -> {
            int call = calls.getAndIncrement();
            if (call == 0) {
                olderStarted.countDown();
                await(releaseOlder);
                return storedRecommendation(metrics.date(), berlinInstant(6, 0));
            }
            return storedRecommendation(metrics.date(), berlinInstant(7, 0));
        };
        TrainingCoach coach = new TrainingCoach(
                date -> completeMetrics(date),
                generator,
                Clock.fixed(berlinInstant(7, 0), BERLIN),
                BERLIN,
                store);
        coach.scheduleExceptionStore = exceptionStore;

        Thread olderThread = new Thread(() -> {
            try {
                olderResult.set(coach.generateDailyRecommendation());
            } catch (Throwable failure) {
                olderFailure.set(failure);
            }
        });
        olderThread.start();
        await(olderStarted);

        TrainingRecommendation newer = coach.generateDailyRecommendation();
        releaseOlder.countDown();
        join(olderThread);

        assertNull(olderFailure.get());
        assertEquals(DAY, olderResult.get().date());
        assertEquals(berlinInstant(6, 0), olderResult.get().generatedAt());
        assertEquals(newer, store.loadLatest().orElseThrow());
        assertEquals(berlinInstant(7, 0), store.loadLatest().orElseThrow().generatedAt());
    }

    private TrainingCoach coachWithClock(Clock clock) {
        RecommendationEngine engine = new RecommendationEngine(
                ReadinessConfig.defaults(),
                WeeklyRhythm.defaults(),
                new DoseAdjustmentConfig(LowReadinessAction.REDUCE),
                clock);
        TrainingCoach coach = new TrainingCoach(
                date -> completeMetrics(date), engine, clock, BERLIN, store);
        coach.scheduleExceptionStore = exceptionStore;
        return coach;
    }

    private TrainingRecommendation storedRecommendation(LocalDate date, Instant generatedAt) {
        return new TrainingRecommendation(
                date,
                ReadinessLevel.MODERATE,
                70,
                ReadinessSource.APP_FORMULA,
                false,
                "Recommendation for " + date,
                List.of("Rationale"),
                List.of(),
                List.of(),
                List.of(),
                null,
                null,
                null,
                List.of(),
                generatedAt);
    }

    private TrainingMetrics completeMetrics(LocalDate date) {
        return new TrainingMetrics(
                date,
                new SleepMetrics(date, 8.0, 90.0),
                new HrvMetrics(date, 70.0, 60.0),
                null,
                List.of());
    }

    private Instant berlinInstant(int hour, int minute) {
        return DAY.atTime(hour, minute).atZone(BERLIN).toInstant();
    }

    private void await(CountDownLatch latch) {
        try {
            assertTrue(latch.await(5, TimeUnit.SECONDS));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AssertionError("Interrupted while waiting for latch", e);
        }
    }

    private void join(Thread thread) {
        try {
            thread.join(5000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AssertionError("Interrupted while joining thread", e);
        }
        assertFalse(thread.isAlive());
    }
}
