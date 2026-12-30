package dev.schaefer.runalyze.mcp.coach;

import dev.schaefer.runalyze.mcp.domain.HrvMetrics;
import dev.schaefer.runalyze.mcp.domain.MetricGroup;
import dev.schaefer.runalyze.mcp.domain.ReadinessLevel;
import dev.schaefer.runalyze.mcp.domain.SleepMetrics;
import dev.schaefer.runalyze.mcp.domain.TrainingMetrics;
import dev.schaefer.runalyze.mcp.domain.TrainingRecommendation;
import dev.schaefer.runalyze.mcp.mcp.McpClientException;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class TrainingCoachTest {

    private static final ZoneId BERLIN = ZoneId.of("Europe/Berlin");
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-29T23:30:00Z"), ZoneId.of("UTC"));

    @Test
    void loadsMetricsForTodayInConfiguredTimezone() {
        AtomicReference<LocalDate> requestedDate = new AtomicReference<>();
        MetricsProvider provider = date -> {
            requestedDate.set(date);
            return completeMetrics(date);
        };
        TrainingCoach coach = new TrainingCoach(provider, new RecommendationEngine(), CLOCK, BERLIN);

        TrainingRecommendation recommendation = coach.generateDailyRecommendation();

        assertEquals(LocalDate.of(2026, 12, 30), requestedDate.get());
        assertEquals(requestedDate.get(), recommendation.date());
        assertEquals(ReadinessLevel.HIGH, recommendation.readiness());
    }

    @Test
    void preventsPublicationWhenRequiredMetricsAreMissing() {
        MetricsProvider provider = date -> TrainingMetrics.empty(date);
        TrainingCoach coach = new TrainingCoach(provider, new RecommendationEngine(), CLOCK, BERLIN);

        MissingRequiredMetricsException exception = assertThrows(
                MissingRequiredMetricsException.class, coach::generateDailyRecommendation);

        assertEquals(List.of(MetricGroup.SLEEP, MetricGroup.HRV), exception.missingMetrics());
    }

    @Test
    void propagatesIntegrationFailureInsteadOfTreatingItAsMissingData() {
        MetricsProvider provider = date -> {
            throw new McpClientException("Runalyze MCP tool 'get_sleep_summary' returned an error");
        };
        TrainingCoach coach = new TrainingCoach(provider, new RecommendationEngine(), CLOCK, BERLIN);

        McpClientException exception = assertThrows(
                McpClientException.class, coach::generateDailyRecommendation);

        assertEquals("Runalyze MCP tool 'get_sleep_summary' returned an error", exception.getMessage());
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
