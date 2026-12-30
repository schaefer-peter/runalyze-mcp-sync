package dev.schaefer.runalyze.mcp.config;

import io.quarkus.runtime.Startup;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import org.eclipse.microprofile.config.inject.ConfigProperty;

/**
 * Binds and validates the daily schedule, retry times and deadline during startup.
 *
 * <p>Invalid schedule values cause construction to fail, which prevents the application
 * from starting with an unusable retry window.
 */
@Startup
@ApplicationScoped
public class CoachScheduleConfigProducer {

    private final CoachScheduleConfig config;

    @Inject
    public CoachScheduleConfigProducer(
            @ConfigProperty(name = "coach.schedule.cron", defaultValue = "0 0 6 * * ?") String cron,
            @ConfigProperty(name = "coach.schedule.retry-times", defaultValue = "06:30,07:00,07:30")
            String retryTimes,
            @ConfigProperty(name = "coach.schedule.deadline", defaultValue = "08:00") String deadline) {
        this.config = CoachScheduleConfig.parse(cron, retryTimes, deadline);
    }

    /**
     * Exposes the validated schedule configuration.
     *
     * @return schedule configuration
     */
    @Produces
    @Singleton
    public CoachScheduleConfig coachScheduleConfig() {
        return config;
    }
}
