package dev.schaefer.runalyze.mcp.coach;

import dev.schaefer.runalyze.mcp.config.WeeklyRhythm;
import dev.schaefer.runalyze.mcp.domain.ScheduleExceptionEntry;
import dev.schaefer.runalyze.mcp.domain.ScheduleExceptionOutcome;
import dev.schaefer.runalyze.mcp.storage.ScheduleExceptionStore;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Manages date-specific schedule exceptions while preserving the recurring weekly rhythm.
 *
 * <p>Exceptions may only deviate a date whose weekly rhythm schedules a session. A move
 * may not collide with another exception, receive two moved sessions, or land on a date
 * whose base rhythm configures a training sport (only configured rest-day targets are
 * allowed) or that already carries an exception or receives a different moved session.
 */
@ApplicationScoped
public class ScheduleExceptionService {

    private final WeeklyRhythm weeklyRhythm;
    private final ScheduleExceptionStore store;

    /**
     * Creates the service with explicit collaborators.
     *
     * @param weeklyRhythm hard weekly rhythm
     * @param store        durable schedule exception store
     */
    @Inject
    public ScheduleExceptionService(WeeklyRhythm weeklyRhythm, ScheduleExceptionStore store) {
        this.weeklyRhythm = weeklyRhythm;
        this.store = store;
    }

    /**
     * Lists all stored schedule exceptions ordered by date.
     *
     * @return immutable list of stored exceptions
     */
    public List<ScheduleExceptionEntry> listExceptions() {
        return store.loadAll();
    }

    /**
     * Finds the stored exception for a date, if any.
     *
     * @param date date to look up
     * @return stored exception for the date
     */
    public Optional<ScheduleExceptionEntry> findException(LocalDate date) {
        Objects.requireNonNull(date, "date must not be null");
        return store.find(date);
    }

    /**
     * Stores or replaces the exception for its date after validating it against the weekly
     * rhythm and all other stored exceptions.
     *
     * @param exception exception to store
     * @return the stored exception
     * @throws ScheduleExceptionConflictException if the exception contradicts the rhythm or
     *                                            another stored exception
     */
    public ScheduleExceptionEntry setException(ScheduleExceptionEntry exception) {
        Objects.requireNonNull(exception, "exception must not be null");
        LocalDate date = exception.date();
        if (weeklyRhythm.sportFor(date.getDayOfWeek()).isEmpty()) {
            throw new ScheduleExceptionConflictException(
                    "Weekly rhythm configures a rest day on " + date);
        }

        List<ScheduleExceptionEntry> others = store.loadAll().stream()
                .filter(existing -> !existing.date().equals(date))
                .toList();

        boolean dateReceivesMove = others.stream()
                .anyMatch(existing -> existing.outcome() == ScheduleExceptionOutcome.MOVE
                        && date.equals(existing.targetDate()));
        if (dateReceivesMove) {
            throw new ScheduleExceptionConflictException(
                    "Date already receives a moved session: " + date);
        }

        if (exception.outcome() == ScheduleExceptionOutcome.MOVE) {
            LocalDate target = exception.targetDate();
            if (weeklyRhythm.sportFor(target.getDayOfWeek()).isPresent()) {
                throw new ScheduleExceptionConflictException(
                        "Move target is a configured training day and cannot displace its sport: " + target);
            }
            boolean targetHasException = others.stream()
                    .anyMatch(existing -> target.equals(existing.date()));
            boolean targetReceivesMove = others.stream()
                    .anyMatch(existing -> existing.outcome() == ScheduleExceptionOutcome.MOVE
                            && target.equals(existing.targetDate()));
            if (targetHasException || targetReceivesMove) {
                throw new ScheduleExceptionConflictException(
                        "Move target already carries or receives a session: " + target);
            }
        }

        store.save(exception);
        return exception;
    }

    /**
     * Clears the exception stored for the given date.
     *
     * @param date date whose exception is cleared
     * @return {@code true} if an exception existed and was removed
     */
    public boolean clearException(LocalDate date) {
        Objects.requireNonNull(date, "date must not be null");
        return store.clear(date);
    }
}
