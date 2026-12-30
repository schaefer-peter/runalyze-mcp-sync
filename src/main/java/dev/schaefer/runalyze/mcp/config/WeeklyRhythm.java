package dev.schaefer.runalyze.mcp.config;

import dev.schaefer.runalyze.mcp.domain.Sport;

import java.time.DayOfWeek;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Configurable weekly training rhythm mapping each weekday to at most one sport or to rest.
 *
 * <p>The rhythm is a hard constraint for recommendation selection: a weekday without a
 * configured sport is a rest day, and a configured sport is never silently replaced by a
 * different sport.
 */
public final class WeeklyRhythm {

    /** Default sport value for Monday. */
    public static final String DEFAULT_MONDAY = "kettlebell";
    /** Default sport value for Tuesday. */
    public static final String DEFAULT_TUESDAY = "running";
    /** Default sport value for Wednesday. */
    public static final String DEFAULT_WEDNESDAY = "kettlebell";
    /** Default sport value for Thursday. */
    public static final String DEFAULT_THURSDAY = "running";
    /** Default sport value for Friday. */
    public static final String DEFAULT_FRIDAY = "kettlebell";
    /** Default sport value for Saturday. */
    public static final String DEFAULT_SATURDAY = "running";
    /** Default sport value for Sunday. */
    public static final String DEFAULT_SUNDAY = "running";

    private static final String REST = "rest";

    private final Map<DayOfWeek, Sport> trainingDays;

    private WeeklyRhythm(Map<DayOfWeek, Sport> trainingDays) {
        this.trainingDays = Collections.unmodifiableMap(new EnumMap<>(trainingDays));
    }

    /**
     * Returns the built-in weekly rhythm defaults.
     *
     * @return default weekly rhythm
     */
    public static WeeklyRhythm defaults() {
        EnumMap<DayOfWeek, String> configured = new EnumMap<>(DayOfWeek.class);
        configured.put(DayOfWeek.MONDAY, DEFAULT_MONDAY);
        configured.put(DayOfWeek.TUESDAY, DEFAULT_TUESDAY);
        configured.put(DayOfWeek.WEDNESDAY, DEFAULT_WEDNESDAY);
        configured.put(DayOfWeek.THURSDAY, DEFAULT_THURSDAY);
        configured.put(DayOfWeek.FRIDAY, DEFAULT_FRIDAY);
        configured.put(DayOfWeek.SATURDAY, DEFAULT_SATURDAY);
        configured.put(DayOfWeek.SUNDAY, DEFAULT_SUNDAY);
        return parse(configured);
    }

    /**
     * Parses a per-weekday configuration map where blank and {@code rest} mean rest day.
     *
     * @param rawByDay configured values by weekday
     * @return validated weekly rhythm
     * @throws IllegalArgumentException if a configured value is not a known sport or rest
     */
    public static WeeklyRhythm parse(Map<DayOfWeek, String> rawByDay) {
        Objects.requireNonNull(rawByDay, "rawByDay must not be null");
        EnumMap<DayOfWeek, Sport> trainingDays = new EnumMap<>(DayOfWeek.class);
        for (Map.Entry<DayOfWeek, String> entry : rawByDay.entrySet()) {
            DayOfWeek day = Objects.requireNonNull(entry.getKey(), "weekday must not be null");
            Optional<Sport> sport = parseSport(day, entry.getValue());
            sport.ifPresent(value -> trainingDays.put(day, value));
        }
        return new WeeklyRhythm(trainingDays);
    }

    /**
     * Returns the configured sport for the given weekday.
     *
     * @param day weekday
     * @return configured sport, or empty for a rest day
     */
    public Optional<Sport> sportFor(DayOfWeek day) {
        Objects.requireNonNull(day, "day must not be null");
        return Optional.ofNullable(trainingDays.get(day));
    }

    /**
     * Returns all configured training days without rest days.
     *
     * @return immutable map of weekdays to configured sports
     */
    public Map<DayOfWeek, Sport> trainingDays() {
        return Collections.unmodifiableMap(new EnumMap<>(trainingDays));
    }

    private static Optional<Sport> parseSport(DayOfWeek day, String rawValue) {
        String value = rawValue == null ? "" : rawValue.trim();
        if (value.isEmpty() || value.equalsIgnoreCase(REST)) {
            return Optional.empty();
        }
        String normalized = value.toUpperCase(Locale.ROOT).replace('-', '_').replace(' ', '_');
        try {
            return Optional.of(Sport.valueOf(normalized));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException(
                    "Unknown sport '" + rawValue + "' for weekly rhythm day " + day + " (expected one of "
                            + "running, kettlebell, bodyweight, yoga, rest)",
                    e);
        }
    }
}
