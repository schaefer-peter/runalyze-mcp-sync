package dev.schaefer.runalyze.mcp.coach;

import dev.schaefer.runalyze.mcp.domain.TrainingMetrics;

import java.time.LocalDate;

/**
 * Provides the metrics snapshot used by the coach for a given day.
 */
public interface MetricsProvider {

    /**
     * Loads the metrics for the given date.
     *
     * @param date date to load metrics for
     * @return metrics snapshot, never {@code null}
     */
    TrainingMetrics loadMetrics(LocalDate date);
}
