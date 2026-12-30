package dev.schaefer.runalyze.mcp.domain;

/**
 * Supported date-specific schedule exception outcomes.
 */
public enum ScheduleExceptionOutcome {
    /** Skip the session scheduled for the date without moving or replacing it. */
    SKIP,
    /** Move the session scheduled for the date to another date. */
    MOVE,
    /** Explicitly substitute the configured sport for the date. */
    SUBSTITUTE
}
