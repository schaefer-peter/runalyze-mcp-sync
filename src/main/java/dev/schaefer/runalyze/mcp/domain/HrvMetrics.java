package dev.schaefer.runalyze.mcp.domain;

import java.time.LocalDate;

/**
 * Heart rate variability (HRV) metrics.
 *
 * @param date       measurement date
 * @param rmssdMs    nightly rMSSD in milliseconds, may be {@code null} if unknown
 * @param baselineMs individual baseline rMSSD in milliseconds, may be {@code null} if unknown
 */
public record HrvMetrics(LocalDate date, Double rmssdMs, Double baselineMs) {
}
