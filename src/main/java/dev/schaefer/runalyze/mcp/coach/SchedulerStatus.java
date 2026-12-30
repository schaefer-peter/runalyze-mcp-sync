package dev.schaefer.runalyze.mcp.coach;

import dev.schaefer.runalyze.mcp.domain.MetricGroup;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

/**
 * Sanitised observable state and outcome of the daily recommendation scheduler.
 *
 * @param state                   current scheduler state
 * @param pendingRetryDate        local date awaiting a retry, {@code null} if none
 * @param nextRetryAt             next configured retry instant for the pending date, may be {@code null}
 * @param deadlineExceededDate    local date whose deadline passed without publication, may be {@code null}
 * @param lastAttemptAt           instant of the last generation attempt, may be {@code null}
 * @param lastFailureCode         safe machine-readable failure code, may be {@code null}
 * @param missingRequiredMetrics  required metric groups reported missing by the last attempt
 * @param deadline                configured local retry deadline
 */
public record SchedulerStatus(
        SchedulerState state,
        LocalDate pendingRetryDate,
        Instant nextRetryAt,
        LocalDate deadlineExceededDate,
        Instant lastAttemptAt,
        String lastFailureCode,
        List<MetricGroup> missingRequiredMetrics,
        LocalTime deadline) {

    public SchedulerStatus {
        state = state == null ? SchedulerState.IDLE : state;
        missingRequiredMetrics = missingRequiredMetrics == null ? List.of() : List.copyOf(missingRequiredMetrics);
    }
}
