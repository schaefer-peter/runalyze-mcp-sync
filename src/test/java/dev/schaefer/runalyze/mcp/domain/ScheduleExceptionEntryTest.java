package dev.schaefer.runalyze.mcp.domain;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ScheduleExceptionTest {

    private static final LocalDate DATE = LocalDate.of(2026, 12, 29);

    @Test
    void createsSkipMoveAndSubstituteExceptions() {
        ScheduleExceptionEntry skip = ScheduleExceptionEntry.skip(DATE);
        assertEquals(ScheduleExceptionOutcome.SKIP, skip.outcome());
        assertEquals(null, skip.targetDate());
        assertEquals(null, skip.sport());

        ScheduleExceptionEntry move = ScheduleExceptionEntry.move(DATE, DATE.plusDays(1));
        assertEquals(ScheduleExceptionOutcome.MOVE, move.outcome());
        assertEquals(DATE.plusDays(1), move.targetDate());
        assertEquals(null, move.sport());

        ScheduleExceptionEntry substitute = ScheduleExceptionEntry.substitute(DATE, Sport.YOGA);
        assertEquals(ScheduleExceptionOutcome.SUBSTITUTE, substitute.outcome());
        assertEquals(null, substitute.targetDate());
        assertEquals(Sport.YOGA, substitute.sport());
    }

    @Test
    void rejectsContradictoryFieldCombinations() {
        assertThrows(IllegalArgumentException.class,
                () -> new ScheduleExceptionEntry(DATE, ScheduleExceptionOutcome.SKIP, DATE.plusDays(1), null));
        assertThrows(IllegalArgumentException.class,
                () -> new ScheduleExceptionEntry(DATE, ScheduleExceptionOutcome.SKIP, null, Sport.YOGA));
        assertThrows(IllegalArgumentException.class,
                () -> new ScheduleExceptionEntry(DATE, ScheduleExceptionOutcome.MOVE, null, null));
        assertThrows(IllegalArgumentException.class,
                () -> new ScheduleExceptionEntry(DATE, ScheduleExceptionOutcome.MOVE, DATE, null));
        assertThrows(IllegalArgumentException.class,
                () -> new ScheduleExceptionEntry(
                        DATE, ScheduleExceptionOutcome.MOVE, DATE.plusDays(1), Sport.YOGA));
        assertThrows(IllegalArgumentException.class,
                () -> new ScheduleExceptionEntry(DATE, ScheduleExceptionOutcome.SUBSTITUTE, null, null));
        assertThrows(IllegalArgumentException.class,
                () -> new ScheduleExceptionEntry(
                        DATE, ScheduleExceptionOutcome.SUBSTITUTE, DATE.plusDays(1), Sport.YOGA));
    }
}
