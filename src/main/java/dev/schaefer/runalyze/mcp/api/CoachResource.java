package dev.schaefer.runalyze.mcp.api;

import dev.schaefer.runalyze.mcp.coach.TrainingCoach;
import dev.schaefer.runalyze.mcp.domain.TrainingRecommendation;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

/**
 * REST endpoint to trigger the coach manually.
 */
@Path("/api/coach")
@ApplicationScoped
@Produces(MediaType.APPLICATION_JSON)
public class CoachResource {

    private final TrainingCoach coach;

    @Inject
    public CoachResource(TrainingCoach coach) {
        this.coach = coach;
    }

    /**
     * Generates a fresh daily recommendation on demand.
     *
     * @return the generated training recommendation
     */
    @POST
    @Path("/trigger")
    public TrainingRecommendation trigger() {
        return coach.generateDailyRecommendation();
    }
}
