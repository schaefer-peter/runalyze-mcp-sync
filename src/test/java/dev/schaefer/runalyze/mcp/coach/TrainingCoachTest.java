package dev.schaefer.runalyze.mcp.coach;

import dev.schaefer.runalyze.mcp.domain.ReadinessLevel;
import dev.schaefer.runalyze.mcp.domain.TrainingMetrics;
import dev.schaefer.runalyze.mcp.domain.TrainingRecommendation;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TrainingCoachTest {

    @Test
    void loadsMetricsForTodayInConfiguredTimezone() {
        AtomicReference<LocalDate> requestedDate = new AtomicReference<>();
        MetricsProvider provider = date -> {
            requestedDate.set(date);
            return TrainingMetrics.empty(date);
        };
        ZoneId berlin = ZoneId.of("Europe/Berlin");
        Clock clock = Clock.fixed(Instant.parse("2026-12-29T23:30:00Z"), ZoneId.of("UTC"));
        TrainingCoach coach = new TrainingCoach(provider, new RecommendationEngine(), clock, berlin);

        TrainingRecommendation recommendation = coach.generateDailyRecommendation();

        assertEquals(LocalDate.of(2026, 12, 30), requestedDate.get());
        assertEquals(requestedDate.get(), recommendation.date());
        assertEquals(ReadinessLevel.UNKNOWN, recommendation.readiness());
    }
}
