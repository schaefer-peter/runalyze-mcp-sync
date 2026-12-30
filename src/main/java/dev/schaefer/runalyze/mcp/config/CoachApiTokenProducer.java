package dev.schaefer.runalyze.mcp.config;

import io.quarkus.runtime.Startup;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import org.eclipse.microprofile.config.inject.ConfigProperty;

/**
 * Binds and validates the static coach API token during application startup.
 *
 * <p>A missing or blank token prevents the application from starting so coach endpoints
 * are never exposed without the required authentication secret.
 */
@Startup
@ApplicationScoped
public class CoachApiTokenProducer {

    private final CoachApiTokenConfig config;

    @Inject
    public CoachApiTokenProducer(
            @ConfigProperty(name = "coach.api-token", defaultValue = "") String token) {
        this.config = new CoachApiTokenConfig(token);
    }

    /**
     * Exposes the validated static coach API token configuration.
     *
     * @return bearer token configuration
     */
    @Produces
    @Singleton
    public CoachApiTokenConfig coachApiTokenConfig() {
        return config;
    }
}
