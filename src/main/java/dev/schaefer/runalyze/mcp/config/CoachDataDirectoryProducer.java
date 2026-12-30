package dev.schaefer.runalyze.mcp.config;

import io.quarkus.runtime.Startup;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import org.eclipse.microprofile.config.inject.ConfigProperty;

/**
 * Binds and validates the persistent data directory during application startup.
 *
 * <p>A blank directory value rejects startup so a misconfigured deployment cannot
 * silently fall back to an accidental working directory.
 */
@Startup
@ApplicationScoped
public class CoachDataDirectoryProducer {

    private final CoachDataDirectory directory;

    @Inject
    public CoachDataDirectoryProducer(
            @ConfigProperty(name = "coach.data-dir", defaultValue = CoachDataDirectory.DEFAULT_RAW)
            String dataDir) {
        this.directory = CoachDataDirectory.parse(dataDir);
    }

    /**
     * Exposes the validated persistent data directory.
     *
     * @return data directory configuration
     */
    @Produces
    @Singleton
    public CoachDataDirectory coachDataDirectory() {
        return directory;
    }
}
