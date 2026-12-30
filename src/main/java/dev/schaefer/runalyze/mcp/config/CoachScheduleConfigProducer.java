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
            @ConfigProperty(name = "coach.schedule.cron", defaultValue = CoachScheduleConfig.DEFAULT_CRON)
            String cron,
            @ConfigProperty(
                    name = "coach.schedule.retry-times",
                    defaultValue = CoachScheduleConfig.DEFAULT_RETRY_TIMES)
            String retryTimes,
            @ConfigProperty(
                    name = "coach.schedule.deadline",
                    defaultValue = CoachScheduleConfig.DEFAULT_DEADLINE)
            String deadline) {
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
