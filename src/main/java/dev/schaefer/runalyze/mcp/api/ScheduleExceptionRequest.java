package dev.schaefer.runalyze.mcp.api;

/**
 * Request payload to set a date-specific schedule exception.
 *
 * <p>Dates and enum values are accepted as strings so invalid input is validated explicitly
 * and mapped to stable sanitised API error codes.
 *
 * @param outcome    exception outcome ({@code SKIP}, {@code MOVE}, {@code SUBSTITUTE})
 * @param targetDate destination date for {@code MOVE}, ISO-8601 local date
 * @param sport      substitute sport for {@code SUBSTITUTE}
 */
public record ScheduleExceptionRequest(String outcome, String targetDate, String sport) {
}
