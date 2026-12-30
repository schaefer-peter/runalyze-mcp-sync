package dev.schaefer.runalyze.mcp.domain;

import java.time.LocalDate;

/**
 * A Runalyze disease or injury entry that is active on a reference date.
 *
 * <p>The entry is considered active when it overlaps the reference date, i.e. it started on or
 * before the date and either has no end date (ongoing) or ends on or after the date.
 *
 * @param id           Runalyze entry id, may be {@code null}
 * @param type         machine-readable disease/injury type
 * @param typeLabel    human-readable disease/injury type label
 * @param title        entry title
 * @param bodyPart     affected body part label, may be {@code null}
 * @param diseaseLabel specific disease/injury label, may be {@code null}
 * @param startDate    inclusive start date
 * @param endDate      inclusive end date, {@code null} for ongoing entries
 * @param current      whether Runalyze marks the entry as current
 */
public record HealthIssue(
        Long id,
        String type,
        String typeLabel,
        String title,
        String bodyPart,
        String diseaseLabel,
        LocalDate startDate,
        LocalDate endDate,
        boolean current) {

    /**
     * Returns whether this entry overlaps the given date.
     *
     * <p>Dates are authoritative: an entry with an open-ended date range counts as active even
     * when {@code current} is {@code false}.
     *
     * @param date reference date
     * @return {@code true} when the entry is active on the date
     */
    public boolean activeOn(LocalDate date) {
        return overlaps(startDate, endDate, date);
    }

    /**
     * Returns whether a date range overlaps the given date.
     *
     * @param startDate inclusive start date, may be {@code null}
     * @param endDate   inclusive end date, {@code null} for open-ended entries
     * @param date      reference date
     * @return {@code true} when the range is active on the date
     */
    public static boolean overlaps(LocalDate startDate, LocalDate endDate, LocalDate date) {
        if (date == null || startDate == null) {
            return false;
        }
        return !startDate.isAfter(date) && (endDate == null || !endDate.isBefore(date));
    }

    /**
     * Returns a human-readable kind label, preferring the Runalyze label over the raw type.
     *
     * @return display kind label
     */
    public String displayType() {
        return typeLabel == null || typeLabel.isBlank() ? type : typeLabel;
    }
}
