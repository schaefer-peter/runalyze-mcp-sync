package dev.schaefer.runalyze.mcp.domain;

import java.time.LocalDate;
import java.util.List;

/**
 * All metrics required to derive a daily training recommendation.
 *
 * <p>Individual metric groups may be {@code null} when the corresponding data is unavailable.
 * {@code runalyzeReadiness} carries a readiness score only when the verified Runalyze schema
 * exposes one; it is {@code null} otherwise.
 *
 * @param date               reference date
 * @param sleep              sleep metrics, may be {@code null}
 * @param hrv                HRV metrics, may be {@code null}
 * @param load               training load metrics, may be {@code null}
 * @param recentActivities   recently completed activities, never {@code null}
 * @param runalyzeReadiness  verified Runalyze-provided readiness score, may be {@code null}
 */
public record TrainingMetrics(
        LocalDate date,
        SleepMetrics sleep,
        HrvMetrics hrv,
        TrainingLoadMetrics load,
        List<ActivitySummary> recentActivities,
        Double runalyzeReadiness) {

    public TrainingMetrics {
        recentActivities = recentActivities == null ? List.of() : List.copyOf(recentActivities);
    }

    /**
     * Creates metrics without a Runalyze-provided readiness score.
     *
     * @param date             reference date
     * @param sleep            sleep metrics, may be {@code null}
     * @param hrv              HRV metrics, may be {@code null}
     * @param load             training load metrics, may be {@code null}
     * @param recentActivities recently completed activities, never {@code null}
     */
    public TrainingMetrics(
            LocalDate date,
            SleepMetrics sleep,
            HrvMetrics hrv,
            TrainingLoadMetrics load,
            List<ActivitySummary> recentActivities) {
        this(date, sleep, hrv, load, recentActivities, null);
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
