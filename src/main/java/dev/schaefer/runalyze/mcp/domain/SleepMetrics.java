package dev.schaefer.runalyze.mcp.domain;

import java.time.LocalDate;

/**
 * Sleep metrics for a single night.
 *
 * @param date          the morning the sleep data belongs to
 * @param durationHours total sleep duration in hours, may be {@code null} if unknown
 * @param qualityScore  sleep quality score between 0 and 100, may be {@code null} if unknown
 */
public record SleepMetrics(LocalDate date, Double durationHours, Double qualityScore) {
}
