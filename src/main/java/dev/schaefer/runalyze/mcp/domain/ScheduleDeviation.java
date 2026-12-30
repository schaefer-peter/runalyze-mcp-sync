package dev.schaefer.runalyze.mcp.domain;

import java.time.LocalDate;
import java.util.Objects;

/**
 * Structured description of how a date-specific schedule exception deviated from the
 * recurring weekly rhythm for one recommendation date.
 *
 * <p>For a {@code MOVE} exception, the source date carries a deviation with a {@code null}
 * effective sport (no session today), while the target date carries a deviation with the
 * moved sport as effective sport. The recurring weekly rhythm itself is never modified.
 *
 * @param outcome       applied exception outcome
 * @param exceptionDate date on which the exception is defined (source date for MOVE)
 * @param targetDate    target date for MOVE, {@code null} otherwise
 * @param sourceSport   sport originally scheduled on the exception date by the weekly rhythm
 * @param effectiveSport sport actually recommended for this date, {@code null} if no session
 * @param explanation   human-readable explanation of the deviation
 */
public record ScheduleDeviation(
        ScheduleExceptionOutcome outcome,
        LocalDate exceptionDate,
        LocalDate targetDate,
        Sport sourceSport,
        Sport effectiveSport,
        String explanation) {

    public ScheduleDeviation {
        Objects.requireNonNull(outcome, "outcome must not be null");
        Objects.requireNonNull(exceptionDate, "exceptionDate must not be null");
        Objects.requireNonNull(sourceSport, "sourceSport must not be null");
        if (explanation == null || explanation.isBlank()) {
            throw new IllegalArgumentException("explanation must not be blank");
        }
        switch (outcome) {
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
