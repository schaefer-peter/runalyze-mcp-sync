package dev.schaefer.runalyze.mcp.api;

import dev.schaefer.runalyze.mcp.coach.ScheduleExceptionConflictException;
import dev.schaefer.runalyze.mcp.coach.ScheduleExceptionService;
import dev.schaefer.runalyze.mcp.domain.ScheduleExceptionEntry;
import dev.schaefer.runalyze.mcp.domain.ScheduleExceptionOutcome;
import dev.schaefer.runalyze.mcp.domain.Sport;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;

/**
 * Authenticated endpoints to set, list, retrieve and clear date-specific schedule exceptions.
 *
 * <p>Exceptions deviate only the affected date and never change the recurring weekly rhythm.
 * Validation errors expose only stable generic codes and a correlation identifier.
 */
@Path("/api/coach/exceptions")
@ApplicationScoped
@Produces(MediaType.APPLICATION_JSON)
@CoachAuthenticated
public class ScheduleExceptionResource {

    private static final String INVALID_SCHEDULE_EXCEPTION = "INVALID_SCHEDULE_EXCEPTION";
    private static final String INVALID_DATE = "INVALID_DATE";
    private static final String UNKNOWN_SPORT = "UNKNOWN_SPORT";
    private static final String CONTRADICTORY_SCHEDULE_EXCEPTION = "CONTRADICTORY_SCHEDULE_EXCEPTION";
    private static final String SCHEDULE_EXCEPTION_NOT_FOUND = "SCHEDULE_EXCEPTION_NOT_FOUND";

    private final ScheduleExceptionService service;

    @Inject
    public ScheduleExceptionResource(ScheduleExceptionService service) {
        this.service = service;
    }

    /**
     * Lists all stored schedule exceptions ordered by date.
     *
     * @return stored schedule exceptions
     */
    @GET
    public List<ScheduleExceptionEntry> list() {
        return service.listExceptions();
    }

    /**
     * Returns the stored schedule exception for one date.
     *
     * @param rawDate ISO-8601 local date
     * @return stored schedule exception
     */
    @GET
    @Path("/{date}")
    public ScheduleExceptionEntry get(@PathParam("date") String rawDate) {
        LocalDate date = parseDate(rawDate);
        return service.findException(date).orElseThrow(
                () -> new ApiException(Response.Status.NOT_FOUND, SCHEDULE_EXCEPTION_NOT_FOUND));
    }

    /**
     * Sets or replaces the schedule exception for one date.
     *
     * @param rawDate ISO-8601 local date
     * @param request exception payload
     * @return stored schedule exception
     */
    @PUT
    @Path("/{date}")
    @Consumes(MediaType.APPLICATION_JSON)
    public ScheduleExceptionEntry set(
            @PathParam("date") String rawDate,
            ScheduleExceptionRequest request) {
        LocalDate date = parseDate(rawDate);
        ScheduleExceptionEntry exception = toDomain(date, request);
        try {
            return service.setException(exception);
        } catch (ScheduleExceptionConflictException e) {
            throw new ApiException(
                    Response.Status.CONFLICT, CONTRADICTORY_SCHEDULE_EXCEPTION);
        }
    }

    /**
     * Clears the schedule exception for one date.
     *
     * @param rawDate ISO-8601 local date
     * @return empty 204 response
     */
    @DELETE
    @Path("/{date}")
    public Response clear(@PathParam("date") String rawDate) {
        LocalDate date = parseDate(rawDate);
        if (!service.clearException(date)) {
            throw new ApiException(Response.Status.NOT_FOUND, SCHEDULE_EXCEPTION_NOT_FOUND);
        }
        return Response.noContent().build();
    }

    private ScheduleExceptionEntry toDomain(LocalDate date, ScheduleExceptionRequest request) {
        if (request == null || isBlank(request.outcome())) {
            throw new ApiException(Response.Status.BAD_REQUEST, INVALID_SCHEDULE_EXCEPTION);
        }
        ScheduleExceptionOutcome outcome = parseOutcome(request.outcome());
        String rawTargetDate = trimToNull(request.targetDate());
        String rawSport = trimToNull(request.sport());
        if (!outcome.acceptsTargetDate() && rawTargetDate != null) {
            throw new ApiException(Response.Status.BAD_REQUEST, INVALID_SCHEDULE_EXCEPTION);
        }
        if (!outcome.acceptsSport() && rawSport != null) {
            throw new ApiException(Response.Status.BAD_REQUEST, INVALID_SCHEDULE_EXCEPTION);
        }
        if (outcome.requiresTargetDate() && rawTargetDate == null) {
            throw new ApiException(Response.Status.BAD_REQUEST, INVALID_SCHEDULE_EXCEPTION);
        }
        if (outcome.requiresSport() && rawSport == null) {
            throw new ApiException(Response.Status.BAD_REQUEST, INVALID_SCHEDULE_EXCEPTION);
        }
        LocalDate targetDate = rawTargetDate == null ? null : parseDate(rawTargetDate);
        Sport sport = rawSport == null ? null : parseSport(rawSport);
        if (outcome == ScheduleExceptionOutcome.MOVE && date.equals(targetDate)) {
            throw new ApiException(
                    Response.Status.CONFLICT, CONTRADICTORY_SCHEDULE_EXCEPTION);
        }
        try {
            return new ScheduleExceptionEntry(date, outcome, targetDate, sport);
        } catch (IllegalArgumentException e) {
            throw new ApiException(Response.Status.BAD_REQUEST, INVALID_SCHEDULE_EXCEPTION);
        }
    }

    private ScheduleExceptionOutcome parseOutcome(String rawOutcome) {
        try {
            return ScheduleExceptionOutcome.parse(rawOutcome);
        } catch (IllegalArgumentException e) {
            throw new ApiException(Response.Status.BAD_REQUEST, INVALID_SCHEDULE_EXCEPTION);
        }
    }

    private Sport parseSport(String rawSport) {
        try {
            return Sport.parse(rawSport);
        } catch (IllegalArgumentException e) {
            throw new ApiException(Response.Status.BAD_REQUEST, UNKNOWN_SPORT);
        }
    }

    private LocalDate parseDate(String rawDate) {
        if (rawDate == null || rawDate.isBlank()) {
            throw new ApiException(Response.Status.BAD_REQUEST, INVALID_DATE);
        }
        try {
            return LocalDate.parse(rawDate.trim());
        } catch (DateTimeParseException e) {
            throw new ApiException(Response.Status.BAD_REQUEST, INVALID_DATE);
        }
    }

    private boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
