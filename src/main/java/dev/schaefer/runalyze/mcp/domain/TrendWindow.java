package dev.schaefer.runalyze.mcp.domain;

import java.time.LocalDate;

/**
 * Shared seven-day trend window definition covering {@code D-7} through {@code D-1}.
 */
public final class TrendWindow {

    /** Number of completed days in a trend window. */
    public static final int DAYS = 7;

    private TrendWindow() {
    }

    /**
     * Returns the first day of the trend window before the reference date.
     *
     * @param referenceDate reference date {@code D}
     * @return window start ({@code D-7})
     */
    public static LocalDate start(LocalDate referenceDate) {
        return referenceDate.minusDays(DAYS);
    }

    /**
     * Returns the last day of the trend window before the reference date.
     *
     * @param referenceDate reference date {@code D}
     * @return window end ({@code D-1})
     */
    public static LocalDate end(LocalDate referenceDate) {
        return referenceDate.minusDays(1);
    }
}
