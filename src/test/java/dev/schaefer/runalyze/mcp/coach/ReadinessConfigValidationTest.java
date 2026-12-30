package dev.schaefer.runalyze.mcp.coach;

import dev.schaefer.runalyze.mcp.config.ReadinessConfig;
import dev.schaefer.runalyze.mcp.config.ReadinessConfigProducer;
import dev.schaefer.runalyze.mcp.domain.MetricGroup;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ReadinessConfigValidationTest {

    @Test
    void exposesProvisionalDefaults() {
        ReadinessConfig config = ReadinessConfig.defaults();

        assertEquals(0.30, config.sleepWeight(), 0.0001);
        assertEquals(0.35, config.hrvWeight(), 0.0001);
        assertEquals(0.35, config.loadWeight(), 0.0001);
        assertEquals(0.10, config.sleepTrendWeight(), 0.0001);
        assertEquals(0.10, config.hrvTrendWeight(), 0.0001);
        assertEquals(80, config.highThreshold());
        assertEquals(55, config.moderateThreshold());
        assertEquals(10.0, config.hardSessionPenalty(), 0.0001);
        assertEquals(90, config.hardSessionDurationMinutes());
        assertEquals(100.0, config.hardSessionLoadThreshold(), 0.0001);
        assertEquals(4, config.trendMinValidDays());
        assertEquals(List.of(MetricGroup.SLEEP, MetricGroup.HRV), config.requiredMetrics());
    }

    @Test
    void rejectsInvalidReadinessConfiguration() {
        assertInvalid(() -> config(-0.1, 0.35, 0.35, 80, 55, 10, 90, 100, 4, List.of()));
        assertInvalid(() -> config(Double.NaN, 0.35, 0.35, 80, 55, 10, 90, 100, 4, List.of()));
        assertInvalid(() -> new ReadinessConfig(
                0.0, 0.0, 0.0, 0.0, 0.0, 80, 55, 10.0, 90, 100.0, 4, List.of()));
        assertInvalid(() -> config(0.30, 0.35, 0.35, 101, 55, 10, 90, 100, 4, List.of()));
        assertInvalid(() -> config(0.30, 0.35, 0.35, 80, -1, 10, 90, 100, 4, List.of()));
        assertInvalid(() -> config(0.30, 0.35, 0.35, 80, 80, 10, 90, 100, 4, List.of()));
        assertInvalid(() -> config(0.30, 0.35, 0.35, 80, 55, -1, 90, 100, 4, List.of()));
        assertInvalid(() -> config(0.30, 0.35, 0.35, 80, 55, 10, 0, 100, 4, List.of()));
        assertInvalid(() -> config(0.30, 0.35, 0.35, 80, 55, 10, 90, 0, 4, List.of()));
        assertInvalid(() -> config(0.30, 0.35, 0.35, 80, 55, 10, 90, 100, 0, List.of()));
        assertInvalid(() -> config(0.30, 0.35, 0.35, 80, 55, 10, 90, 100, 8, List.of()));
        assertInvalid(() -> config(0.30, 0.35, 0.35, 80, 55, 10, 90, 100, 4,
                List.of(MetricGroup.SLEEP, MetricGroup.SLEEP)));
    }

    @Test
    void parsesRequiredMetricGroupsCaseInsensitivelyWithCommonSeparators() {
        assertEquals(List.of(MetricGroup.SLEEP, MetricGroup.TRAINING_LOAD, MetricGroup.ACTIVITIES),
                MetricGroup.parseList(" sleep, training-load , ACTIVITIES "));
        assertEquals(List.of(), MetricGroup.parseList(""));
        assertEquals(List.of(), MetricGroup.parseList("  "));
    }

    @Test
    void rejectsUnknownRequiredMetricGroups() {
        assertInvalid(() -> MetricGroup.parseList("sleep, blood_pressure"));
        assertInvalid(() -> MetricGroup.parse("unknown"));
    }

    @Test
    void producerRejectsInvalidReadinessConfigDuringConstruction() {
        assertInvalid(() -> new ReadinessConfigProducer(
                -1.0, 0.35, 0.35, 0.10, 0.10, 80, 55, 10.0, 90, 100.0, 4,
                Optional.of("sleep,hrv")));
        assertInvalid(() -> new ReadinessConfigProducer(
                0.30, 0.35, 0.35, 0.10, 0.10, 80, 55, 10.0, 90, 100.0, 4,
                Optional.of("sleep,unknown")));
    }

    @Test
    void producerBuildsValidatedReadinessConfig() {
        ReadinessConfigProducer producer = new ReadinessConfigProducer(
                0.40, 0.30, 0.20, 0.05, 0.05, 85, 60, 12.0, 75, 110.0, 5,
                Optional.of("sleep,training-load"));

        ReadinessConfig config = producer.readinessConfig();

        assertEquals(0.40, config.sleepWeight(), 0.0001);
        assertEquals(85, config.highThreshold());
        assertEquals(60, config.moderateThreshold());
        assertEquals(List.of(MetricGroup.SLEEP, MetricGroup.TRAINING_LOAD), config.requiredMetrics());
    }

    private void assertInvalid(Runnable action) {
        assertThrows(IllegalArgumentException.class, action::run);
    }

    private ReadinessConfig config(
            double sleepWeight,
            double hrvWeight,
            double loadWeight,
            int highThreshold,
            int moderateThreshold,
            double penalty,
            int hardDurationMinutes,
            double hardLoadThreshold,
            int trendMinValidDays,
            List<MetricGroup> requiredMetrics) {
        return new ReadinessConfig(
                sleepWeight,
                hrvWeight,
                loadWeight,
                0.10,
                0.10,
                highThreshold,
                moderateThreshold,
                penalty,
                hardDurationMinutes,
                hardLoadThreshold,
                trendMinValidDays,
                requiredMetrics);
    }
}
