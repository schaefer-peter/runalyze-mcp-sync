package dev.schaefer.runalyze.mcp.api;

import dev.schaefer.runalyze.mcp.coach.TrainingCoach;
import dev.schaefer.runalyze.mcp.domain.TrainingRecommendation;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

/**
 * REST endpoints to retrieve the latest recommendation and trigger the coach manually.
 *
 * <p>All endpoints under this path require the configured static bearer token.
 */
@Path("/api/coach")
@ApplicationScoped
@Produces(MediaType.APPLICATION_JSON)
@CoachAuthenticated
public class CoachResource {

    private final TrainingCoach coach;

    @Inject
    public CoachResource(TrainingCoach coach) {
        this.coach = coach;
    }

    /**
     * Returns the latest persisted valid recommendation.
     *
     * @return the latest training recommendation
     */
    @GET
    @Path("/latest")
    public TrainingRecommendation latest() {
        return coach.latestRecommendation().orElseThrow(
                () -> new ApiException(Response.Status.NOT_FOUND, "RECOMMENDATION_NOT_FOUND"));
    }

    /**
     * Generates and persists a fresh daily recommendation on demand.
     *
     * @return the generated training recommendation
     */
    @POST
    @Path("/trigger")
    public TrainingRecommendation trigger() {
        return coach.generateDailyRecommendation();
    }
}
