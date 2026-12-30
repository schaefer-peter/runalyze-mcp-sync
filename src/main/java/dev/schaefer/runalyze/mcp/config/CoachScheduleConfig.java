package dev.schaefer.runalyze.mcp.config;

import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;

/**
 * Validated configuration of the daily recommendation schedule and retry window.
 *
 * <p>Cron, retry times and deadline are interpreted in the configured coach timezone.
 * Retry times are local times and must not be later than the deadline.
 *
 * @param cron       Quartz cron expression for the daily generation
 * @param retryTimes local times at which missing required metrics may be retried, sorted ascending
 * @param deadline   local time after which no further retry is attempted
 */
public record CoachScheduleConfig(
        String cron,
        List<LocalTime> retryTimes,
        LocalTime deadline) {

    /** Default daily generation cron expression. */
    public static final String DEFAULT_CRON = "0 0 6 * * ?";
    /** Default comma-separated retry times. */
    public static final String DEFAULT_RETRY_TIMES = "06:30,07:00,07:30";
    /** Default retry deadline. */
    public static final String DEFAULT_DEADLINE = "08:00";

    public CoachScheduleConfig {
        if (cron == null || cron.isBlank()) {
            throw new IllegalArgumentException("cron must not be blank");
        }
        cron = cron.trim();
        if (retryTimes == null) {
            throw new IllegalArgumentException("retryTimes must not be null");
        }
        if (retryTimes.stream().anyMatch(Objects::isNull)) {
            throw new IllegalArgumentException("retryTimes must not contain null entries");
        }
        if (new HashSet<>(retryTimes).size() != retryTimes.size()) {
            throw new IllegalArgumentException("retryTimes must not contain duplicates");
        }
        if (deadline == null) {
            throw new IllegalArgumentException("deadline must not be null");
        }
        List<LocalTime> sorted = new ArrayList<>(retryTimes);
        sorted.sort(Comparator.naturalOrder());
        for (LocalTime retryTime : sorted) {
            if (retryTime.isAfter(deadline)) {
                throw new IllegalArgumentException("retryTimes must not be later than deadline");
            }
        }
        retryTimes = List.copyOf(sorted);
    }

    /**
     * Returns the provisional default schedule configuration.
     *
     * @return default schedule configuration
     */
    public static CoachScheduleConfig defaults() {
        return parse(DEFAULT_CRON, DEFAULT_RETRY_TIMES, DEFAULT_DEADLINE);
    }

    /**
     * Parses and validates schedule configuration properties.
     *
     * @param cron       Quartz cron expression for the daily generation
     * @param retryTimes comma-separated local retry times in ISO format ({@code HH:mm})
     * @param deadline   local deadline time in ISO format ({@code HH:mm})
     * @return validated schedule configuration
     * @throws IllegalArgumentException if any configured value is invalid
     */
    public static CoachScheduleConfig parse(String cron, String retryTimes, String deadline) {
        return new CoachScheduleConfig(cron, parseRetryTimes(retryTimes), parseTime("deadline", deadline));
    }

    private static List<LocalTime> parseRetryTimes(String rawRetryTimes) {
        if (rawRetryTimes == null) {
            throw new IllegalArgumentException("retryTimes must not be null");
        }
        if (rawRetryTimes.isBlank()) {
            return List.of();
        }
        List<LocalTime> times = new ArrayList<>();
        for (String part : rawRetryTimes.split(",", -1)) {
            String trimmed = part.trim();
            if (trimmed.isEmpty()) {
                throw new IllegalArgumentException("retryTimes must not contain empty entries");
            }
            times.add(parseTime("retry time", trimmed));
        }
        return List.copyOf(times);
    }

    private static LocalTime parseTime(String name, String rawValue) {
        if (rawValue == null || rawValue.isBlank()) {
            throw new IllegalArgumentException(name + " must not be blank");
        }
        try {
            return LocalTime.parse(rawValue.trim());
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException(name + " must be an ISO local time (HH:mm)", e);
        }
    }
}
