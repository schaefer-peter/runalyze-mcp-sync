package dev.schaefer.runalyze.mcp.domain;

import java.time.LocalDate;

/**
 * Compact summary of a completed activity.
 *
 * @param id              Runalyze activity identifier
 * @param date            activity date
 * @param sport           sport label, e.g. {@code running} or {@code strength_training}
 * @param durationMinutes moving duration in minutes, may be {@code null} if unknown
 * @param distanceKm      distance in kilometers, {@code null} for non-distance activities
 * @param trainingLoad    training load score, {@code null} if unknown
 */
public record ActivitySummary(
        long id,
        LocalDate date,
        String sport,
        Integer durationMinutes,
        Double distanceKm,
        Double trainingLoad) {
}
