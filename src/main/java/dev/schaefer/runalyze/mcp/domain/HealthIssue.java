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
     * @param date reference date
     * @return {@code true} when the entry is active on the date
     */
    public boolean activeOn(LocalDate date) {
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
