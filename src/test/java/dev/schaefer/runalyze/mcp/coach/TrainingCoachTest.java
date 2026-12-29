package dev.schaefer.runalyze.mcp.coach;

import dev.schaefer.runalyze.mcp.domain.ReadinessLevel;
import dev.schaefer.runalyze.mcp.domain.TrainingMetrics;
import dev.schaefer.runalyze.mcp.domain.TrainingRecommendation;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TrainingCoachTest {

    @Test
    void loadsMetricsForTodayAndDelegatesToEngine() {
        AtomicReference<LocalDate> requestedDate = new AtomicReference<>();
        MetricsProvider provider = date -> {
            requestedDate.set(date);
            return TrainingMetrics.empty(date);
        };
        TrainingCoach coach = new TrainingCoach(provider, new RecommendationEngine());

        TrainingRecommendation recommendation = coach.generateDailyRecommendation();

        assertEquals(LocalDate.now(), requestedDate.get());
        assertEquals(requestedDate.get(), recommendation.date());
        assertEquals(ReadinessLevel.UNKNOWN, recommendation.readiness());
    }
}
