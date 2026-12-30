package dev.schaefer.runalyze.mcp.api;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.time.Clock;

/**
 * Lightweight health endpoint for NAS monitoring and container health checks.
 */
@Path("/api/health")
@ApplicationScoped
@Produces(MediaType.APPLICATION_JSON)
public class HealthResource {

    private final String applicationName;
    private final String applicationVersion;
    private final Clock clock;

    @Inject
    public HealthResource(
            @ConfigProperty(name = "quarkus.application.name", defaultValue = "runalyze-mcp-sync")
            String applicationName,
            @ConfigProperty(name = "quarkus.application.version", defaultValue = "unknown")
            String applicationVersion,
            Clock clock) {
        this.applicationName = applicationName;
        this.applicationVersion = applicationVersion;
        this.clock = clock;
    }

    @GET
    public HealthResponse health() {
        return new HealthResponse("UP", applicationName, applicationVersion, clock.instant());
    }
}
