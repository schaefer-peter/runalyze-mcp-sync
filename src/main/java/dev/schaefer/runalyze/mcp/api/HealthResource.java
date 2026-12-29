package dev.schaefer.runalyze.mcp.api;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.time.Instant;

/**
 * Lightweight health endpoint for NAS monitoring and container health checks.
 */
@Path("/api/health")
@ApplicationScoped
@Produces(MediaType.APPLICATION_JSON)
public class HealthResource {

    private final String applicationName;
    private final String applicationVersion;

    public HealthResource(
            @ConfigProperty(name = "quarkus.application.name", defaultValue = "runalyze-mcp-sync")
            String applicationName,
            @ConfigProperty(name = "quarkus.application.version", defaultValue = "unknown")
            String applicationVersion) {
        this.applicationName = applicationName;
        this.applicationVersion = applicationVersion;
    }

    @GET
    public HealthResponse health() {
        return new HealthResponse("UP", applicationName, applicationVersion, Instant.now());
    }
}
