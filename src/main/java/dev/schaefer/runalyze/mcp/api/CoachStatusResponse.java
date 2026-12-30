package dev.schaefer.runalyze.mcp.api;

import dev.schaefer.runalyze.mcp.coach.SchedulerState;
import dev.schaefer.runalyze.mcp.domain.MetricGroup;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

/**
 * Sanitised status of the latest recommendation and the daily scheduler.
 *
 * <p>Exposes only dates, machine-readable state/failure codes and missing metric group
 * names; no recommendation payloads, tokens or upstream messages are included.
 *
 * @param today                   current local date in the configured timezone
 * @param latestRecommendationDate date of the stored latest recommendation, may be {@code null}
 * @param latestRecommendationStale whether no recommendation exists or its date is not today
 * @param schedulerState          scheduler state
 * @param pendingRetryDate        local date awaiting a retry, may be {@code null}
 * @param nextRetryAt             next configured retry instant, may be {@code null}
 * @param deadlineExceededDate    local date whose deadline passed without publication, may be {@code null}
 * @param lastAttemptAt           instant of the last scheduler attempt, may be {@code null}
 * @param lastFailureCode         safe machine-readable scheduler failure code, may be {@code null}
 * @param missingRequiredMetrics  required metric groups missing on the last attempt
 * @param deadline                configured local retry deadline
 */
public record CoachStatusResponse(
        LocalDate today,
        LocalDate latestRecommendationDate,
        boolean latestRecommendationStale,
        SchedulerState schedulerState,
        LocalDate pendingRetryDate,
        Instant nextRetryAt,
        LocalDate deadlineExceededDate,
        Instant lastAttemptAt,
        String lastFailureCode,
        List<MetricGroup> missingRequiredMetrics,
        LocalTime deadline) {

    public CoachStatusResponse {
        schedulerState = schedulerState == null ? SchedulerState.IDLE : schedulerState;
        missingRequiredMetrics = missingRequiredMetrics == null ? List.of() : List.copyOf(missingRequiredMetrics);
    }
}
