package dev.schaefer.runalyze.mcp.coach;

import dev.schaefer.runalyze.mcp.config.WeeklyRhythm;
import dev.schaefer.runalyze.mcp.config.WeeklyRhythmProducer;
import dev.schaefer.runalyze.mcp.domain.Sport;
import org.junit.jupiter.api.Test;

import java.time.DayOfWeek;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WeeklyRhythmTest {

    @Test
    void defaultsFollowTheConfiguredExampleRhythm() {
        WeeklyRhythm rhythm = WeeklyRhythm.defaults();

        assertEquals(Optional.of(Sport.KETTLEBELL), rhythm.sportFor(DayOfWeek.MONDAY));
        assertEquals(Optional.of(Sport.RUNNING), rhythm.sportFor(DayOfWeek.TUESDAY));
        assertEquals(Optional.of(Sport.KETTLEBELL), rhythm.sportFor(DayOfWeek.WEDNESDAY));
        assertEquals(Optional.of(Sport.RUNNING), rhythm.sportFor(DayOfWeek.THURSDAY));
        assertEquals(Optional.of(Sport.KETTLEBELL), rhythm.sportFor(DayOfWeek.FRIDAY));
        assertEquals(Optional.of(Sport.RUNNING), rhythm.sportFor(DayOfWeek.SATURDAY));
        assertEquals(Optional.of(Sport.RUNNING), rhythm.sportFor(DayOfWeek.SUNDAY));
    }

    @Test
    void parsesConfiguredWeekdaysCaseInsensitivelyAndTreatsRestAsNoSport() {
        WeeklyRhythm rhythm = WeeklyRhythm.parse(Map.of(
                DayOfWeek.MONDAY, "kettlebell",
                DayOfWeek.TUESDAY, " rest ",
                DayOfWeek.WEDNESDAY, "Running",
                DayOfWeek.THURSDAY, "",
                DayOfWeek.FRIDAY, "BODYWEIGHT",
                DayOfWeek.SATURDAY, "yoga",
                DayOfWeek.SUNDAY, "  "));

        assertEquals(Optional.of(Sport.KETTLEBELL), rhythm.sportFor(DayOfWeek.MONDAY));
        assertTrue(rhythm.sportFor(DayOfWeek.TUESDAY).isEmpty());
        assertEquals(Optional.of(Sport.RUNNING), rhythm.sportFor(DayOfWeek.WEDNESDAY));
        assertTrue(rhythm.sportFor(DayOfWeek.THURSDAY).isEmpty());
        assertEquals(Optional.of(Sport.BODYWEIGHT), rhythm.sportFor(DayOfWeek.FRIDAY));
        assertEquals(Optional.of(Sport.YOGA), rhythm.sportFor(DayOfWeek.SATURDAY));
        assertTrue(rhythm.sportFor(DayOfWeek.SUNDAY).isEmpty());
    }

    @Test
    void rejectsUnknownSportNamesDuringConfigurationParsing() {
        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> WeeklyRhythm.parse(Map.of(DayOfWeek.TUESDAY, "swimming")));

        assertTrue(exception.getMessage().contains("swimming"));
    }

    @Test
    void producerBuildsWeeklyRhythmAndRejectsInvalidSports() {
        WeeklyRhythmProducer producer = new WeeklyRhythmProducer(
                "kettlebell", "rest", "running", "bodyweight", "yoga", "running", "rest");

        WeeklyRhythm rhythm = producer.weeklyRhythm();

        assertEquals(Optional.of(Sport.KETTLEBELL), rhythm.sportFor(DayOfWeek.MONDAY));
        assertTrue(rhythm.sportFor(DayOfWeek.TUESDAY).isEmpty());
        assertEquals(Optional.of(Sport.RUNNING), rhythm.sportFor(DayOfWeek.WEDNESDAY));
        assertEquals(Optional.of(Sport.BODYWEIGHT), rhythm.sportFor(DayOfWeek.THURSDAY));
        assertEquals(Optional.of(Sport.YOGA), rhythm.sportFor(DayOfWeek.FRIDAY));
        assertEquals(Optional.of(Sport.RUNNING), rhythm.sportFor(DayOfWeek.SATURDAY));
        assertTrue(rhythm.sportFor(DayOfWeek.SUNDAY).isEmpty());

        assertThrows(IllegalArgumentException.class, () -> new WeeklyRhythmProducer(
                "kettlebell", "swimming", "running", "bodyweight", "yoga", "running", "rest"));
    }
}
