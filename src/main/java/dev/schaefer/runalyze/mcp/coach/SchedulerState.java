package dev.schaefer.runalyze.mcp.coach;

/**
 * Machine-readable outcome state of the daily recommendation scheduler.
 */
public enum SchedulerState {
    /** No scheduled generation attempt has run yet. */
    IDLE,
    /** The latest scheduled or retried generation published a recommendation. */
    PUBLISHED,
    /** Required metric groups are missing and configured retry times remain pending. */
    PENDING_RETRY,
    /** Required metric groups were still missing when the deadline was reached. */
    DEADLINE_EXCEEDED,
    /** The latest attempt failed for a reason other than missing required metrics. */
    FAILED
}
