package dev.schaefer.runalyze.mcp.domain;

import java.time.LocalDate;
import java.util.List;

/**
 * Completed-day HRV history used to derive the seven-day HRV trend.
 *
 * <p>The window covers {@code D-7} through {@code D-1} and excludes today so that today's
 * HRV is not counted twice. Days without an HRV measurement are absent from
 * {@code measurements}. The reference baseline comes from Runalyze calculations.
 *
 * @param windowStart  first day of the trend window ({@code D-7})
 * @param windowEnd    last day of the trend window ({@code D-1})
 * @param baselineMs   reference rMSSD baseline in milliseconds, may be {@code null}
 * @param measurements available HRV records inside the window
 */
public record HrvHistory(
        LocalDate windowStart,
        LocalDate windowEnd,
        Double baselineMs,
        List<HrvMetrics> measurements) {

    public HrvHistory {
        measurements = measurements == null ? List.of() : List.copyOf(measurements);
    }
}
