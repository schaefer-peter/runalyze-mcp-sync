package dev.schaefer.runalyze.mcp.config;

import io.quarkus.runtime.Startup;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.time.DayOfWeek;
import java.util.EnumMap;
import java.util.Map;

/**
 * Binds and validates the per-weekday weekly rhythm during application startup.
 *
 * <p>Blank values and {@code rest} configure a rest day. Any unknown sport name causes
 * construction to fail, which prevents the application from starting with an invalid rhythm.
 */
@Startup
@ApplicationScoped
public class WeeklyRhythmProducer {

    private final WeeklyRhythm rhythm;

    @Inject
    public WeeklyRhythmProducer(
            @ConfigProperty(name = "coach.weekly-rhythm.monday", defaultValue = WeeklyRhythm.DEFAULT_MONDAY)
            String monday,
            @ConfigProperty(name = "coach.weekly-rhythm.tuesday", defaultValue = WeeklyRhythm.DEFAULT_TUESDAY)
            String tuesday,
            @ConfigProperty(name = "coach.weekly-rhythm.wednesday", defaultValue = WeeklyRhythm.DEFAULT_WEDNESDAY)
            String wednesday,
            @ConfigProperty(name = "coach.weekly-rhythm.thursday", defaultValue = WeeklyRhythm.DEFAULT_THURSDAY)
            String thursday,
            @ConfigProperty(name = "coach.weekly-rhythm.friday", defaultValue = WeeklyRhythm.DEFAULT_FRIDAY)
            String friday,
            @ConfigProperty(name = "coach.weekly-rhythm.saturday", defaultValue = WeeklyRhythm.DEFAULT_SATURDAY)
            String saturday,
            @ConfigProperty(name = "coach.weekly-rhythm.sunday", defaultValue = WeeklyRhythm.DEFAULT_SUNDAY)
            String sunday) {
        Map<DayOfWeek, String> configured = new EnumMap<>(DayOfWeek.class);
        configured.put(DayOfWeek.MONDAY, monday);
        configured.put(DayOfWeek.TUESDAY, tuesday);
        configured.put(DayOfWeek.WEDNESDAY, wednesday);
        configured.put(DayOfWeek.THURSDAY, thursday);
        configured.put(DayOfWeek.FRIDAY, friday);
        configured.put(DayOfWeek.SATURDAY, saturday);
        configured.put(DayOfWeek.SUNDAY, sunday);
        this.rhythm = WeeklyRhythm.parse(configured);
    }

    /**
     * Exposes the validated weekly rhythm.
     *
     * @return weekly rhythm configuration
     */
    @Produces
    @Singleton
    public WeeklyRhythm weeklyRhythm() {
        return rhythm;
    }
}
