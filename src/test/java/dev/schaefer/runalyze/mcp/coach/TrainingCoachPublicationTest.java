package dev.schaefer.runalyze.mcp.coach;

import dev.schaefer.runalyze.mcp.config.CoachDataDirectory;
import dev.schaefer.runalyze.mcp.config.DoseAdjustmentConfig;
import dev.schaefer.runalyze.mcp.config.LowReadinessAction;
import dev.schaefer.runalyze.mcp.config.ReadinessConfig;
import dev.schaefer.runalyze.mcp.config.RecommendationEngineSettings;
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
        MutableClock clock = new MutableClock(berlinInstant(6, 0), BERLIN);
        MetricsProvider provider = date -> {
            if (calls.getAndIncrement() == 0) {
                olderStarted.countDown();
                await(releaseOlder);
            }
            return completeMetrics(date);
        };
        RecommendationEngine engine = TestEngines.engine(
                ReadinessConfig.defaults(),
                WeeklyRhythm.defaults(),
                new DoseAdjustmentConfig(LowReadinessAction.REDUCE),
                clock);
        TrainingCoach coach = new TrainingCoach(
                provider, engine, clock, BERLIN, store, exceptionStore);

        Thread olderThread = new Thread(() -> {
            try {
                olderResult.set(coach.generateDailyRecommendation());
            } catch (Throwable failure) {
                olderFailure.set(failure);
            }
        });
        olderThread.start();
        await(olderStarted);

        clock.advanceTo(berlinInstant(7, 0));
        TrainingRecommendation newer = coach.generateDailyRecommendation();
        releaseOlder.countDown();
        join(olderThread);

        assertNull(olderFailure.get());
        assertEquals(DAY, olderResult.get().date());
        assertEquals(berlinInstant(6, 0), olderResult.get().generatedAt());
        assertEquals(newer, store.loadLatest().orElseThrow());
        assertEquals(berlinInstant(7, 0), store.loadLatest().orElseThrow().generatedAt());
    }

    @Test
    void concurrentOlderRunFinishingLastAtFixedClockCannotOverwriteNewerResult() {
        CountDownLatch olderStarted = new CountDownLatch(1);
        CountDownLatch releaseOlder = new CountDownLatch(1);
        AtomicInteger calls = new AtomicInteger();
        AtomicReference<TrainingRecommendation> olderResult = new AtomicReference<>();
        MetricsProvider provider = date -> {
            if (calls.getAndIncrement() == 0) {
                olderStarted.countDown();
                await(releaseOlder);
                return completeMetrics(date);
            }
            return new TrainingMetrics(
                    date,
                    new SleepMetrics(date, 5.0, 35.0),
                    new HrvMetrics(date, 45.0, 60.0),
                    null,
                    List.of());
        };
        Clock fixedClock = Clock.fixed(berlinInstant(7, 0), BERLIN);
        RecommendationEngine engine = new RecommendationEngine(
                RecommendationEngineSettings.builder()
                        .clock(fixedClock)
                        .build());
        TrainingCoach coach = new TrainingCoach(
                provider, engine, fixedClock, BERLIN, store, exceptionStore);

        Thread olderThread = new Thread(() -> olderResult.set(coach.generateDailyRecommendation()));
        olderThread.start();
        await(olderStarted);

        TrainingRecommendation newer = coach.generateDailyRecommendation();
        releaseOlder.countDown();
        join(olderThread);

        assertEquals(berlinInstant(7, 0), olderResult.get().generatedAt());
        assertEquals(berlinInstant(7, 0), newer.generatedAt());
        assertEquals(newer.readinessScore(), store.loadLatest().orElseThrow().readinessScore());
        assertEquals(newer, store.loadLatest().orElseThrow());
    }

    @Test
    void manualRegenerationAtFixedClockReplacesStoredRecommendation() {
        AtomicInteger calls = new AtomicInteger();
        MetricsProvider provider = date -> {
            if (calls.getAndIncrement() == 0) {
                return completeMetrics(date);
            }
            return new TrainingMetrics(
                    date,
                    new SleepMetrics(date, 5.0, 35.0),
                    new HrvMetrics(date, 45.0, 60.0),
                    null,
                    List.of());
        };
        Clock fixedClock = Clock.fixed(berlinInstant(7, 0), BERLIN);
        RecommendationEngine engine = TestEngines.engine(
                ReadinessConfig.defaults(),
                WeeklyRhythm.defaults(),
                new DoseAdjustmentConfig(LowReadinessAction.REDUCE),
                fixedClock);
        TrainingCoach coach = new TrainingCoach(
                provider, engine, fixedClock, BERLIN, store, exceptionStore);

        TrainingRecommendation first = coach.generateDailyRecommendation();
        TrainingRecommendation second = coach.generateDailyRecommendation();

        assertEquals(first.generatedAt(), second.generatedAt());
        assertTrue(first.readinessScore() != second.readinessScore());
        assertEquals(second, store.loadLatest().orElseThrow());
    }

    private TrainingCoach coachWithClock(Clock clock) {
        RecommendationEngine engine = TestEngines.engine(
                ReadinessConfig.defaults(),
                WeeklyRhythm.defaults(),
                new DoseAdjustmentConfig(LowReadinessAction.REDUCE),
                clock);
        return new TrainingCoach(
                date -> completeMetrics(date), engine, clock, BERLIN, store, exceptionStore);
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
