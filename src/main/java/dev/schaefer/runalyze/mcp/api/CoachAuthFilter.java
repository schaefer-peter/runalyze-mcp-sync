package dev.schaefer.runalyze.mcp.api;

import dev.schaefer.runalyze.mcp.config.CoachApiTokenConfig;
import jakarta.annotation.Priority;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.Priorities;
import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.container.ContainerRequestFilter;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.Provider;
import org.jboss.logging.Logger;

/**
 * Protects name-bound coach endpoints with the configured static bearer token.
 *
 * <p>The health endpoint is not name-bound and therefore remains open for container health
 * checks. Rejected requests receive a sanitised 401 response and never echo credentials.
 */
@CoachAuthenticated
@Provider
@ApplicationScoped
@Priority(Priorities.AUTHENTICATION)
public class CoachAuthFilter implements ContainerRequestFilter {

    private static final Logger LOG = Logger.getLogger(CoachAuthFilter.class);

    private final CoachApiTokenConfig tokenConfig;
    private final ApiErrors errors;

    @Inject
    public CoachAuthFilter(CoachApiTokenConfig tokenConfig, ApiErrors errors) {
        this.tokenConfig = tokenConfig;
        this.errors = errors;
    }

    @Override
    public void filter(ContainerRequestContext requestContext) {
        String authorization = requestContext.getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
        if (!tokenConfig.authorizes(authorization)) {
            LOG.warnf("Rejected unauthenticated coach request for path /%s",
                    requestContext.getUriInfo().getPath());
            requestContext.abortWith(errors.response(Response.Status.UNAUTHORIZED, "UNAUTHORIZED"));
        }
    }
}
