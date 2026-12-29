package dev.schaefer.runalyze.mcp.config;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;

/**
 * Produces the application's logical clock and configured timezone.
 *
 * <p>The timezone is an explicit IANA zone and defaults to {@code Europe/Berlin}. Tests and
 * local runs can pin the clock with {@code coach.clock.fixed-instant}.
 */
@ApplicationScoped
public class ClockProducer {

    private final ZoneId zoneId;
    private final Clock clock;

    @Inject
    public ClockProducer(
            @ConfigProperty(name = "coach.timezone", defaultValue = "Europe/Berlin") String timezone,
            @ConfigProperty(name = "coach.clock.fixed-instant", defaultValue = "") String fixedInstant) {
        this.zoneId = ZoneId.of(timezone);
        this.clock = fixedInstant == null || fixedInstant.isBlank()
                ? Clock.system(zoneId)
                : Clock.fixed(Instant.parse(fixedInstant.trim()), zoneId);
    }

    @Produces
    @Singleton
    public Clock clock() {
        return clock;
    }

    @Produces
    @Singleton
    public ZoneId zoneId() {
        return zoneId;
    }
}
