package dev.schaefer.runalyze.mcp.config;

import io.quarkus.runtime.Startup;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.logging.Logger;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Optional;

/**
 * Produces the application's logical clock and configured timezone.
 *
 * <p>The timezone is an explicit IANA zone and defaults to {@code Europe/Berlin}. Tests and
 * local runs can pin the clock with {@code coach.clock.fixed-instant}.
 */
@Startup
@ApplicationScoped
public class ClockProducer {

    /** Default IANA timezone for logical dates and scheduling. */
    public static final String DEFAULT_TIMEZONE = "Europe/Berlin";

    private static final Logger LOG = Logger.getLogger(ClockProducer.class);

    private final ZoneId zoneId;
    private final Clock clock;

    @Inject
    public ClockProducer(
            @ConfigProperty(name = "coach.timezone", defaultValue = DEFAULT_TIMEZONE) String timezone,
            @ConfigProperty(name = "coach.clock.fixed-instant") Optional<String> fixedInstant) {
        this.zoneId = ZoneId.of(timezone);
        String instant = fixedInstant.map(String::trim).filter(value -> !value.isEmpty()).orElse(null);
        if (instant != null) {
            LOG.warn("Fixed coach clock is enabled via coach.clock.fixed-instant (test-only setting)");
        }
        this.clock = instant == null ? Clock.system(zoneId) : Clock.fixed(Instant.parse(instant), zoneId);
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
