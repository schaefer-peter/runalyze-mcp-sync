package dev.schaefer.runalyze.mcp.domain;

import java.time.LocalDate;

/**
 * Supported date-specific schedule exception outcomes.
 */
public enum ScheduleExceptionOutcome {
    /** Skip the session scheduled for the date without moving or replacing it. */
    SKIP,
    /** Move the session scheduled for the date to another date. */
    MOVE,
    /** Explicitly substitute the configured sport for the date. */
    SUBSTITUTE;

    /**
     * Parses a configured or client-supplied outcome name.
     *
     * @param rawValue raw outcome value
     * @return matching outcome
     * @throws IllegalArgumentException if the value is blank or unknown
     */
    public static ScheduleExceptionOutcome parse(String rawValue) {
        return EnumParsing.parse(ScheduleExceptionOutcome.class, rawValue, "schedule exception outcome");
    }

    /**
     * Whether an exception request for this outcome may carry a target date.
     *
     * @return {@code true} only for {@link #MOVE}
     */
    public boolean acceptsTargetDate() {
        return this == MOVE;
    }

    /**
     * Whether an exception request for this outcome must carry a target date.
     *
     * @return {@code true} only for {@link #MOVE}
     */
    public boolean requiresTargetDate() {
        return this == MOVE;
    }

    /**
     * Whether an exception request for this outcome may carry a substitute sport.
     *
     * @return {@code true} only for {@link #SUBSTITUTE}
     */
    public boolean acceptsSport() {
        return this == SUBSTITUTE;
    }

    /**
     * Whether an exception request for this outcome must carry a substitute sport.
     *
     * @return {@code true} only for {@link #SUBSTITUTE}
     */
    public boolean requiresSport() {
        return this == SUBSTITUTE;
    }

    /**
     * Validates the field combination of a schedule exception entry.
     *
     * @param date       date the exception applies to
     * @param targetDate destination date for MOVE, otherwise {@code null}
     * @param sport      substitute sport for SUBSTITUTE, otherwise {@code null}
     * @throws IllegalArgumentException if the combination contradicts this outcome
     */
    public void validateEntry(LocalDate date, LocalDate targetDate, Sport sport) {
        if (!acceptsTargetDate() && targetDate != null) {
            throw new IllegalArgumentException(
                    name() + " schedule exception must not carry targetDate");
        }
        if (!acceptsSport() && sport != null) {
            throw new IllegalArgumentException(
                    name() + " schedule exception must not carry sport");
        }
        if (requiresTargetDate()) {
            if (targetDate == null) {
                throw new IllegalArgumentException(
                        "MOVE schedule exception requires targetDate");
            }
            if (targetDate.equals(date)) {
                throw new IllegalArgumentException(
                        "MOVE schedule exception targetDate must differ from date");
            }
        }
        if (requiresSport() && sport == null) {
            throw new IllegalArgumentException(
                    "SUBSTITUTE schedule exception requires sport");
        }
    }

    /**
     * Validates the field combination of a schedule deviation record.
     *
     * @param exceptionDate date on which the exception is defined
     * @param targetDate    target date for MOVE, otherwise {@code null}
     * @param sourceSport   sport originally scheduled on the exception date
     * @param effectiveSport sport actually recommended, may be {@code null}
     * @throws IllegalArgumentException if the combination contradicts this outcome
     */
    public void validateDeviation(
            LocalDate exceptionDate, LocalDate targetDate, Sport sourceSport, Sport effectiveSport) {
        switch (this) {
            case SKIP -> {
                if (targetDate != null || effectiveSport != null) {
                    throw new IllegalArgumentException(
                            "SKIP deviation must not carry targetDate or effectiveSport");
                }
            }
            case SUBSTITUTE -> {
                if (targetDate != null || effectiveSport == null) {
                    throw new IllegalArgumentException(
                            "SUBSTITUTE deviation requires effectiveSport and no targetDate");
                }
            }
            case MOVE -> {
                if (targetDate == null || targetDate.equals(exceptionDate)) {
                    throw new IllegalArgumentException(
                            "MOVE deviation requires a distinct targetDate");
                }
                if (effectiveSport != null && effectiveSport != sourceSport) {
                    throw new IllegalArgumentException(
                            "MOVE deviation effectiveSport must match the moved sourceSport");
                }
            }
        }
    }
}
