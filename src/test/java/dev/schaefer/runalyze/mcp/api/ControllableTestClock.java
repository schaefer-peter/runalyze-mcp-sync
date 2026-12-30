package dev.schaefer.runalyze.mcp.api;

import jakarta.enterprise.context.ApplicationScoped;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;

/**
 * Test-only alternative clock enabled by status API test profiles.
 */
@ApplicationScoped
@jakarta.enterprise.inject.Alternative
public class ControllableTestClock extends Clock {

    private static final ZoneId BERLIN = ZoneId.of("Europe/Berlin");
    private static final Instant INITIAL = Instant.parse("2026-12-29T05:00:00Z");

    private volatile Instant instant = INITIAL;

    public void reset() {
        this.instant = INITIAL;
    }

    public void setInstant(Instant newInstant) {
        this.instant = newInstant;
    }

    @Override
    public ZoneId getZone() {
        return BERLIN;
    }

    @Override
    public Clock withZone(ZoneId zone) {
        return Clock.fixed(instant, zone);
    }

    @Override
    public Instant instant() {
        return instant;
    }
}
