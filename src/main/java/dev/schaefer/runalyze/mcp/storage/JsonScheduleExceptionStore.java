package dev.schaefer.runalyze.mcp.storage;

import dev.schaefer.runalyze.mcp.config.CoachDataDirectory;
import dev.schaefer.runalyze.mcp.domain.ScheduleExceptionEntry;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Persists schedule exceptions as an atomic JSON document in the configured data directory.
 *
 * <p>Writes go to a temporary file in the same directory and are moved into place
 * atomically, so a failed write never leaves a partially written exception file.
 */
@ApplicationScoped
public class JsonScheduleExceptionStore implements ScheduleExceptionStore {

    /** File name of the persisted schedule exceptions inside the data directory. */
    public static final String FILE_NAME = "schedule-exceptions.json";

    private final Path dataDirectory;
    private final Path exceptionsFile;

    /**
     * Creates a file-backed store for the configured data directory.
     *
     * @param dataDirectory configured data directory
     */
    @Inject
    public JsonScheduleExceptionStore(CoachDataDirectory dataDirectory) {
        this.dataDirectory = dataDirectory.path();
        this.exceptionsFile = dataDirectory.path().resolve(FILE_NAME);
    }

    @Override
    public synchronized List<ScheduleExceptionEntry> loadAll() {
        if (!Files.exists(exceptionsFile)) {
            return List.of();
        }
        ScheduleExceptionEntry[] stored = AtomicJsonFile.read(
                exceptionsFile,
                ScheduleExceptionEntry[].class,
                "Stored schedule exceptions are empty",
                "Unable to read stored schedule exceptions",
                ScheduleExceptionStorageException::new);
        List<ScheduleExceptionEntry> sorted = new ArrayList<>(List.of(stored));
        sorted.sort(Comparator.comparing(ScheduleExceptionEntry::date));
        return List.copyOf(sorted);
    }

    @Override
    public synchronized Optional<ScheduleExceptionEntry> find(LocalDate date) {
        Objects.requireNonNull(date, "date must not be null");
        return loadAll().stream()
                .filter(exception -> exception.date().equals(date))
                .findFirst();
    }

    @Override
    public synchronized void save(ScheduleExceptionEntry exception) {
        Objects.requireNonNull(exception, "exception must not be null");
        List<ScheduleExceptionEntry> next = new ArrayList<>(loadAll());
        next.removeIf(existing -> existing.date().equals(exception.date()));
        next.add(exception);
        next.sort(Comparator.comparing(ScheduleExceptionEntry::date));
        writeAll(next);
    }

    @Override
    public synchronized boolean clear(LocalDate date) {
        Objects.requireNonNull(date, "date must not be null");
        List<ScheduleExceptionEntry> next = new ArrayList<>(loadAll());
        boolean removed = next.removeIf(existing -> existing.date().equals(date));
        if (removed) {
            writeAll(next);
        }
        return removed;
    }

    private void writeAll(List<ScheduleExceptionEntry> exceptions) {
        AtomicJsonFile.write(
                dataDirectory,
                exceptionsFile,
                exceptions,
                "Unable to persist schedule exceptions",
                ScheduleExceptionStorageException::new);
    }
}
