package dev.schaefer.runalyze.mcp.storage;

import dev.schaefer.runalyze.mcp.domain.ScheduleExceptionEntry;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * Durable storage boundary for date-specific schedule exceptions.
 */
public interface ScheduleExceptionStore {

    /**
     * Loads all stored schedule exceptions ordered by date.
     *
     * @return immutable list of stored exceptions
     */
    List<ScheduleExceptionEntry> loadAll();

    /**
     * Finds the exception stored for the given date, if any.
     *
     * @param date date to look up
     * @return stored exception for the date
     */
    Optional<ScheduleExceptionEntry> find(LocalDate date);

    /**
     * Stores or replaces the exception for its date.
     *
     * @param exception exception to persist
     */
    void save(ScheduleExceptionEntry exception);

    /**
     * Removes the exception stored for the given date, if any.
     *
     * @param date date whose exception is cleared
     * @return {@code true} if an exception was removed
     */
    boolean clear(LocalDate date);
}
