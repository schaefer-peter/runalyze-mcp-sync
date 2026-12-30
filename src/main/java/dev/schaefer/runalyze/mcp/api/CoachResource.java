package dev.schaefer.runalyze.mcp.api;

import dev.schaefer.runalyze.mcp.coach.SchedulerStatus;
import dev.schaefer.runalyze.mcp.coach.TrainingCoach;
import dev.schaefer.runalyze.mcp.coach.TrainingScheduler;
import dev.schaefer.runalyze.mcp.domain.TrainingRecommendation;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Optional;

/**
 * REST endpoints to retrieve the latest recommendation, inspect status and trigger the
 * coach manually.
 *
 * <p>All endpoints under this path require the configured static bearer token.
 */
@Path("/api/coach")
@ApplicationScoped
@Produces(MediaType.APPLICATION_JSON)
@CoachAuthenticated
public class CoachResource {

    private final TrainingCoach coach;
    private final TrainingScheduler scheduler;
    private final Clock clock;
    private final ZoneId zoneId;

    @Inject
    public CoachResource(
            TrainingCoach coach,
            TrainingScheduler scheduler,
            Clock clock,
            ZoneId zoneId) {
        this.coach = coach;
        this.scheduler = scheduler;
        this.clock = clock;
        this.zoneId = zoneId;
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
     * Returns sanitised observability information about the latest recommendation and the
     * scheduler outcome, including reasons for missing or stale recommendations.
     *
     * @return coach status snapshot
     */
    @GET
    @Path("/status")
    public CoachStatusResponse status() {
        LocalDate today = clock.instant().atZone(zoneId).toLocalDate();
        Optional<TrainingRecommendation> latest = coach.latestRecommendation();
        LocalDate latestDate = latest.map(TrainingRecommendation::date).orElse(null);
        boolean stale = latestDate == null || !latestDate.equals(today);
        SchedulerStatus schedulerStatus = scheduler.status();
        return new CoachStatusResponse(
                today,
                latestDate,
                stale,
                schedulerStatus.state(),
                schedulerStatus.pendingRetryDate(),
                schedulerStatus.nextRetryAt(),
                schedulerStatus.deadlineExceededDate(),
                schedulerStatus.lastAttemptAt(),
                schedulerStatus.lastFailureCode(),
                schedulerStatus.missingRequiredMetrics(),
                schedulerStatus.deadline());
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
