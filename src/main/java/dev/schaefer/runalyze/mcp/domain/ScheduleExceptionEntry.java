package dev.schaefer.runalyze.mcp.domain;

import java.time.LocalDate;
import java.util.Objects;

/**
 * A date-specific deviation from the recurring weekly rhythm.
 *
 * <p>Exceptions are keyed by the date they apply to. They never alter the recurring
 * weekly rhythm: a {@code SKIP} leaves the date without a session, a {@code MOVE} moves
 * the session to a different date, and a {@code SUBSTITUTE} explicitly replaces the
 * configured sport for the date.
 *
 * @param date      date the exception applies to
 * @param outcome   exception outcome
 * @param targetDate destination date for {@code MOVE}, {@code null} otherwise
 * @param sport     substitute sport for {@code SUBSTITUTE}, {@code null} otherwise
 */
public record ScheduleExceptionEntry(
        LocalDate date,
        ScheduleExceptionOutcome outcome,
        LocalDate targetDate,
        Sport sport) {

    public ScheduleExceptionEntry {
        Objects.requireNonNull(date, "date must not be null");
        Objects.requireNonNull(outcome, "outcome must not be null");
        switch (outcome) {
            case SKIP -> {
                if (targetDate != null || sport != null) {
                    throw new IllegalArgumentException(
                            "SKIP schedule exception must not carry targetDate or sport");
                }
            }
            case MOVE -> {
                if (targetDate == null || sport != null) {
                    throw new IllegalArgumentException(
                            "MOVE schedule exception requires targetDate and no sport");
                }
                if (targetDate.equals(date)) {
                    throw new IllegalArgumentException(
                            "MOVE schedule exception targetDate must differ from date");
                }
            }
            case SUBSTITUTE -> {
                if (sport == null || targetDate != null) {
                    throw new IllegalArgumentException(
                            "SUBSTITUTE schedule exception requires sport and no targetDate");
                }
            }
        }
    }

    /**
     * Creates a skip exception for the given date.
     *
     * @param date date whose session is skipped
     * @return skip schedule exception
     */
    public static ScheduleExceptionEntry skip(LocalDate date) {
        return new ScheduleExceptionEntry(date, ScheduleExceptionOutcome.SKIP, null, null);
    }

    /**
     * Creates a move exception moving the session of {@code date} to {@code targetDate}.
     *
     * @param date       source date
     * @param targetDate destination date, must differ from {@code date}
     * @return move schedule exception
     */
    public static ScheduleExceptionEntry move(LocalDate date, LocalDate targetDate) {
        return new ScheduleExceptionEntry(date, ScheduleExceptionOutcome.MOVE, targetDate, null);
    }

    /**
     * Creates a sport substitution exception for the given date.
     *
     * @param date  date whose session sport is substituted
     * @param sport explicit substitute sport
     * @return substitute schedule exception
     */
    public static ScheduleExceptionEntry substitute(LocalDate date, Sport sport) {
        return new ScheduleExceptionEntry(date, ScheduleExceptionOutcome.SUBSTITUTE, null, sport);
    }
}
