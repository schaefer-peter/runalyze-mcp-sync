package dev.schaefer.runalyze.mcp.storage;

import dev.schaefer.runalyze.mcp.config.CoachDataDirectory;
import dev.schaefer.runalyze.mcp.domain.ScheduleExceptionEntry;
import dev.schaefer.runalyze.mcp.domain.ScheduleExceptionOutcome;
import dev.schaefer.runalyze.mcp.domain.Sport;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ScheduleExceptionStoreTest {

    private static final LocalDate DATE = LocalDate.of(2026, 12, 29);
    private static final LocalDate NEXT_DAY = LocalDate.of(2026, 12, 30);

    @TempDir
    Path tempDir;

    @Test
    void persistsSkipExceptionAcrossStoreInstances() {
        JsonScheduleExceptionStore writer = newStore();
        ScheduleExceptionEntry skip = ScheduleExceptionEntry.skip(DATE);

        writer.save(skip);

        JsonScheduleExceptionStore reader = newStore();
        assertEquals(List.of(skip), reader.loadAll());
        assertEquals(Optional.of(skip), reader.find(DATE));
        assertEquals(ScheduleExceptionOutcome.SKIP, reader.find(DATE).orElseThrow().outcome());
        assertTrue(reader.find(DATE.minusDays(1)).isEmpty());
    }

    @Test
    void roundTripsMoveAndSubstituteExceptionsAndKeepsThemOrderedByDate() {
        JsonScheduleExceptionStore store = newStore();
        ScheduleExceptionEntry substitute = ScheduleExceptionEntry.substitute(NEXT_DAY, Sport.YOGA);
        ScheduleExceptionEntry move = ScheduleExceptionEntry.move(DATE, NEXT_DAY.plusDays(1));

        store.save(substitute);
        store.save(move);

        JsonScheduleExceptionStore reader = newStore();
        assertEquals(List.of(move, substitute), reader.loadAll());
        assertEquals(Optional.of(move), reader.find(DATE));
        assertEquals(Optional.of(substitute), reader.find(NEXT_DAY));
        assertEquals(ScheduleExceptionOutcome.MOVE, reader.find(DATE).orElseThrow().outcome());
        assertEquals(NEXT_DAY.plusDays(1), reader.find(DATE).orElseThrow().targetDate());
        assertEquals(ScheduleExceptionOutcome.SUBSTITUTE, reader.find(NEXT_DAY).orElseThrow().outcome());
        assertEquals(Sport.YOGA, reader.find(NEXT_DAY).orElseThrow().sport());
    }

    @Test
    void replacesExceptionForSameDateWithoutLeavingTemporaryFiles() throws IOException {
        JsonScheduleExceptionStore store = newStore();
        ScheduleExceptionEntry first = ScheduleExceptionEntry.skip(DATE);
        ScheduleExceptionEntry replacement = ScheduleExceptionEntry.substitute(DATE, Sport.KETTLEBELL);

        store.save(first);
        store.save(replacement);

        assertEquals(List.of(replacement), newStore().loadAll());
        try (Stream<Path> files = Files.list(tempDir)) {
            assertEquals(List.of(tempDir.resolve(JsonScheduleExceptionStore.FILE_NAME)), files.toList());
        }
    }

    @Test
    void clearsExceptionAndReportsWhetherOneExisted() {
        JsonScheduleExceptionStore store = newStore();
        ScheduleExceptionEntry move = ScheduleExceptionEntry.move(DATE, NEXT_DAY);
        store.save(move);

        assertTrue(store.clear(DATE));
        assertFalse(store.clear(DATE));
        assertTrue(newStore().loadAll().isEmpty());
    }

    @Test
    void rejectsCorruptedStoredJson() throws IOException {
        Files.writeString(tempDir.resolve(JsonScheduleExceptionStore.FILE_NAME), "{\"date\":\"not-a-date\"}");
        JsonScheduleExceptionStore store = newStore();

        assertThrows(ScheduleExceptionStorageException.class, store::loadAll);
    }

    private JsonScheduleExceptionStore newStore() {
        return new JsonScheduleExceptionStore(new CoachDataDirectory(tempDir));
    }
}
