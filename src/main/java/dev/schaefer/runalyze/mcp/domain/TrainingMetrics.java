package dev.schaefer.runalyze.mcp.domain;

import java.time.LocalDate;
import java.util.List;

/**
 * All metrics required to derive a daily training recommendation.
 *
 * <p>Individual metric groups may be {@code null} when the corresponding data is unavailable.
 *
 * @param date             reference date
 * @param sleep            sleep metrics, may be {@code null}
 * @param hrv              HRV metrics, may be {@code null}
 * @param load             training load metrics, may be {@code null}
 * @param recentActivities recently completed activities, never {@code null}
 */
public record TrainingMetrics(
        LocalDate date,
        SleepMetrics sleep,
        HrvMetrics hrv,
        TrainingLoadMetrics load,
        List<ActivitySummary> recentActivities) {

    public TrainingMetrics {
        recentActivities = recentActivities == null ? List.of() : List.copyOf(recentActivities);
    }

    /**
     * Creates a metrics snapshot without any data.
     *
     * @param date reference date
     * @return empty metrics snapshot
     */
    public static TrainingMetrics empty(LocalDate date) {
        return new TrainingMetrics(date, null, null, null, List.of());
    }
}
