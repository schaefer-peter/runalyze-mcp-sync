package dev.schaefer.runalyze.mcp.api;

import dev.schaefer.runalyze.mcp.config.ReadinessConfig;
import dev.schaefer.runalyze.mcp.domain.MetricGroup;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.QuarkusTestProfile;
import io.quarkus.test.junit.TestProfile;
import jakarta.inject.Inject;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

@QuarkusTest
@TestProfile(ReadinessConfigBindingTest.CustomReadinessProfile.class)
class ReadinessConfigBindingTest {

    @Inject
    ReadinessConfig config;

    @Test
    void bindsAndValidatesReadinessConfigurationFromProperties() {
        assertEquals(0.50, config.sleepWeight(), 0.0001);
        assertEquals(0.25, config.hrvWeight(), 0.0001);
        assertEquals(0.25, config.loadWeight(), 0.0001);
        assertEquals(0.0, config.sleepTrendWeight(), 0.0001);
        assertEquals(0.0, config.hrvTrendWeight(), 0.0001);
        assertEquals(85, config.highThreshold());
        assertEquals(60, config.moderateThreshold());
        assertEquals(15.0, config.hardSessionPenalty(), 0.0001);
        assertEquals(75, config.hardSessionDurationMinutes());
        assertEquals(120.0, config.hardSessionLoadThreshold(), 0.0001);
        assertEquals(5, config.trendMinValidDays());
        assertEquals(List.of(MetricGroup.SLEEP, MetricGroup.TRAINING_LOAD), config.requiredMetrics());
    }

    public static class CustomReadinessProfile implements QuarkusTestProfile {

        @Override
        public Map<String, String> getConfigOverrides() {
            return Map.ofEntries(
                    Map.entry("coach.readiness.weight.sleep", "0.50"),
                    Map.entry("coach.readiness.weight.hrv", "0.25"),
                    Map.entry("coach.readiness.weight.load", "0.25"),
                    Map.entry("coach.readiness.weight.sleep-trend", "0.00"),
                    Map.entry("coach.readiness.weight.hrv-trend", "0.00"),
                    Map.entry("coach.readiness.threshold.high", "85"),
                    Map.entry("coach.readiness.threshold.moderate", "60"),
                    Map.entry("coach.readiness.hard-session.penalty", "15"),
                    Map.entry("coach.readiness.hard-session.duration-minutes", "75"),
                    Map.entry("coach.readiness.hard-session.load", "120"),
                    Map.entry("coach.readiness.trend.min-valid-days", "5"),
                    Map.entry("coach.readiness.required-metrics", "sleep, training-load"));
        }
    }
}
