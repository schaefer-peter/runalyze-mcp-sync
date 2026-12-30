package dev.schaefer.runalyze.mcp.coach;

import dev.schaefer.runalyze.mcp.config.CoachDataDirectory;
import dev.schaefer.runalyze.mcp.config.WeeklyRhythm;
import dev.schaefer.runalyze.mcp.domain.ScheduleExceptionEntry;
import dev.schaefer.runalyze.mcp.domain.Sport;
import dev.schaefer.runalyze.mcp.storage.JsonScheduleExceptionStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ScheduleExceptionServiceTest {

    private static final LocalDate TUESDAY = LocalDate.of(2026, 12, 29);
    private static final LocalDate WEDNESDAY = LocalDate.of(2026, 12, 30);
    private static final LocalDate THURSDAY = LocalDate.of(2026, 12, 31);
    private static final LocalDate FRIDAY = LocalDate.of(2027, 1, 1);

    @TempDir
    Path tempDir;

    @Test
    void storesSkipMoveAndSubstituteExceptions() {
        ScheduleExceptionService service = newService();
        ScheduleExceptionEntry skip = ScheduleExceptionEntry.skip(TUESDAY);
        ScheduleExceptionEntry substitute = ScheduleExceptionEntry.substitute(WEDNESDAY, Sport.YOGA);
        ScheduleExceptionEntry move = ScheduleExceptionEntry.move(THURSDAY, FRIDAY);

        service.setException(skip);
        service.setException(substitute);
        service.setException(move);

        assertEquals(List.of(skip, substitute, move), service.listExceptions());
        assertEquals(skip, service.findException(TUESDAY).orElseThrow());
    }

    @Test
    void rejectsExceptionOnConfiguredRestDay() {
        ScheduleExceptionService service = newService();

        assertThrows(ScheduleExceptionConflictException.class,
                () -> service.setException(ScheduleExceptionEntry.substitute(FRIDAY, Sport.RUNNING)));
        assertTrue(service.listExceptions().isEmpty());
    }

    @Test
    void rejectsMoveOntoDateThatAlreadyHasAnException() {
        ScheduleExceptionService service = newService();
        service.setException(ScheduleExceptionEntry.skip(WEDNESDAY));

        assertThrows(ScheduleExceptionConflictException.class,
                () -> service.setException(ScheduleExceptionEntry.move(TUESDAY, WEDNESDAY)));
    }

    @Test
    void rejectsExceptionOnDateThatReceivesAMovedSession() {
        ScheduleExceptionService service = newService();
        service.setException(ScheduleExceptionEntry.move(TUESDAY, WEDNESDAY));

        assertThrows(ScheduleExceptionConflictException.class,
                () -> service.setException(ScheduleExceptionEntry.substitute(WEDNESDAY, Sport.YOGA)));
        assertThrows(ScheduleExceptionConflictException.class,
                () -> service.setException(ScheduleExceptionEntry.skip(WEDNESDAY)));
    }

    @Test
    void rejectsTwoMovesToTheSameTargetDate() {
        ScheduleExceptionService service = newService();
        service.setException(ScheduleExceptionEntry.move(TUESDAY, FRIDAY));

        assertThrows(ScheduleExceptionConflictException.class,
                () -> service.setException(ScheduleExceptionEntry.move(THURSDAY, FRIDAY)));
    }

    @Test
    void rejectsMovingFromDateThatReceivesAnotherMovedSession() {
        ScheduleExceptionService service = newService();
        service.setException(ScheduleExceptionEntry.move(TUESDAY, WEDNESDAY));

        assertThrows(ScheduleExceptionConflictException.class,
                () -> service.setException(ScheduleExceptionEntry.move(WEDNESDAY, THURSDAY)));
    }

    @Test
    void replacingExceptionForSameDateChecksRemainingConflicts() {
        ScheduleExceptionService service = newService();
        service.setException(ScheduleExceptionEntry.move(TUESDAY, WEDNESDAY));
        ScheduleExceptionEntry replacement = ScheduleExceptionEntry.substitute(TUESDAY, Sport.YOGA);

        service.setException(replacement);

        assertEquals(List.of(replacement), service.listExceptions());
        assertEquals(replacement, service.findException(TUESDAY).orElseThrow());

        service.setException(ScheduleExceptionEntry.skip(WEDNESDAY));
        assertEquals(2, service.listExceptions().size());
    }

    @Test
    void clearsStoredException() {
        ScheduleExceptionService service = newService();
        service.setException(ScheduleExceptionEntry.skip(TUESDAY));

        assertTrue(service.clearException(TUESDAY));
        assertFalse(service.clearException(TUESDAY));
        assertTrue(service.listExceptions().isEmpty());
    }

    private ScheduleExceptionService newService() {
        WeeklyRhythm rhythm = WeeklyRhythm.parse(Map.of(
                DayOfWeek.TUESDAY, "running",
                DayOfWeek.WEDNESDAY, "kettlebell",
                DayOfWeek.THURSDAY, "running",
                DayOfWeek.FRIDAY, "rest"));
        JsonScheduleExceptionStore store = new JsonScheduleExceptionStore(new CoachDataDirectory(tempDir));
        ScheduleExceptionService service = new ScheduleExceptionService();
        service.weeklyRhythm = rhythm;
        service.store = store;
        return service;
    }
}
