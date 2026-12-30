package dev.schaefer.runalyze.mcp.domain;

/**
 * Availability and coverage assessment of a seven-day trend component.
 *
 * <p>A trend is available only when the configured minimum number of valid days is met.
 * Missing days are neither zero nor neutral values; they are simply not counted as valid.
 *
 * @param component   trend component type
 * @param available   whether the trend contributed to the readiness score
 * @param validDays   number of valid days inside the seven-day window
 * @param windowDays  number of days in the trend window (always seven)
 * @param minValidDays configured minimum valid-day coverage
 * @param explanation human-readable display of availability, coverage and tendency
 */
public record TrendAssessment(
        ReadinessComponentType component,
        boolean available,
        int validDays,
        int windowDays,
        int minValidDays,
        String explanation) {
}
