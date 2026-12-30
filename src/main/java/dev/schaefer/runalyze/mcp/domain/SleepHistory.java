package dev.schaefer.runalyze.mcp.domain;

import java.time.LocalDate;
import java.util.List;

/**
 * Completed-day sleep history used to derive the seven-day sleep trend.
 *
 * <p>The window covers {@code D-7} through {@code D-1} and excludes today so that today's
 * sleep is not counted twice. Days without sleep data are absent from {@code nights}.
 *
 * @param windowStart first day of the trend window ({@code D-7})
 * @param windowEnd   last day of the trend window ({@code D-1})
 * @param nights      available non-nap sleep records inside the window
 */
public record SleepHistory(
        LocalDate windowStart,
        LocalDate windowEnd,
        List<SleepMetrics> nights) {

    public SleepHistory {
        nights = nights == null ? List.of() : List.copyOf(nights);
    }

    /**
     * Creates an empty history for the seven completed days before the given date.
     *
     * @param date reference date ({@code D})
     * @return empty sleep history covering {@code D-7} through {@code D-1}
     */
    public static SleepHistory empty(LocalDate date) {
        return new SleepHistory(TrendWindow.start(date), TrendWindow.end(date), List.of());
    }
}
