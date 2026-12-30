package dev.schaefer.runalyze.mcp.domain;

import java.time.LocalDate;
import java.util.List;

/**
 * All metrics required to derive a daily training recommendation.
 *
 * <p>Individual metric groups may be {@code null} when the corresponding data is unavailable.
 * {@code runalyzeReadiness} carries a readiness score only when the verified Runalyze schema
 * exposes one; it is {@code null} otherwise. {@code sleepHistory} and {@code hrvHistory}
 * carry the seven completed days before the reference date for trend components.
 *
 * @param date               reference date
 * @param sleep              sleep metrics, may be {@code null}
 * @param hrv                HRV metrics, may be {@code null}
 * @param load               training load metrics, may be {@code null}
 * @param recentActivities   recently completed activities, never {@code null}
 * @param runalyzeReadiness  verified Runalyze-provided readiness score, may be {@code null}
 * @param sleepHistory       seven-day sleep history excluding the reference date, may be {@code null}
 * @param hrvHistory         seven-day HRV history excluding the reference date, may be {@code null}
 * @param activeHealthIssues health disease/injury entries active on the reference date, never {@code null}
 */
public record TrainingMetrics(
        LocalDate date,
        SleepMetrics sleep,
        HrvMetrics hrv,
        TrainingLoadMetrics load,
        List<ActivitySummary> recentActivities,
        Double runalyzeReadiness,
        SleepHistory sleepHistory,
        HrvHistory hrvHistory,
        List<HealthIssue> activeHealthIssues) {

    public TrainingMetrics {
        recentActivities = recentActivities == null ? List.of() : List.copyOf(recentActivities);
        activeHealthIssues = activeHealthIssues == null ? List.of() : List.copyOf(activeHealthIssues);
    }

    /**
     * Creates metrics without active health issues.
     *
     * @param date              reference date
     * @param sleep             sleep metrics, may be {@code null}
     * @param hrv               HRV metrics, may be {@code null}
     * @param load              training load metrics, may be {@code null}
     * @param recentActivities  recently completed activities, never {@code null}
     * @param runalyzeReadiness verified Runalyze-provided readiness score, may be {@code null}
     * @param sleepHistory      seven-day sleep history excluding the reference date, may be {@code null}
     * @param hrvHistory        seven-day HRV history excluding the reference date, may be {@code null}
     */
    public TrainingMetrics(
            LocalDate date,
            SleepMetrics sleep,
            HrvMetrics hrv,
            TrainingLoadMetrics load,
            List<ActivitySummary> recentActivities,
            Double runalyzeReadiness,
            SleepHistory sleepHistory,
            HrvHistory hrvHistory) {
        this(date, sleep, hrv, load, recentActivities, runalyzeReadiness, sleepHistory, hrvHistory, List.of());
    }

    /**
     * Creates metrics without a Runalyze-provided readiness score or trend histories.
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
        this(date, sleep, hrv, load, recentActivities, null, null, null, List.of());
    }

    /**
     * Creates metrics without trend histories.
     *
     * @param date              reference date
     * @param sleep             sleep metrics, may be {@code null}
     * @param hrv               HRV metrics, may be {@code null}
     * @param load              training load metrics, may be {@code null}
     * @param recentActivities  recently completed activities, never {@code null}
     * @param runalyzeReadiness verified Runalyze-provided readiness score, may be {@code null}
     */
    public TrainingMetrics(
            LocalDate date,
            SleepMetrics sleep,
            HrvMetrics hrv,
            TrainingLoadMetrics load,
            List<ActivitySummary> recentActivities,
            Double runalyzeReadiness) {
        this(date, sleep, hrv, load, recentActivities, runalyzeReadiness, null, null, List.of());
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
