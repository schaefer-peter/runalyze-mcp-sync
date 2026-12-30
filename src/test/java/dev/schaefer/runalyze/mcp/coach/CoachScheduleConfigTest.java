package dev.schaefer.runalyze.mcp.coach;

import dev.schaefer.runalyze.mcp.config.CoachScheduleConfig;
import dev.schaefer.runalyze.mcp.config.CoachScheduleConfigProducer;
import org.junit.jupiter.api.Test;

import java.time.LocalTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CoachScheduleConfigTest {

    @Test
    void exposesProvisionalDefaults() {
        CoachScheduleConfig config = CoachScheduleConfig.defaults();

        assertEquals("0 0 6 * * ?", config.cron());
        assertEquals(List.of(LocalTime.of(6, 30), LocalTime.of(7, 0), LocalTime.of(7, 30)),
                config.retryTimes());
        assertEquals(LocalTime.of(8, 0), config.deadline());
    }

    @Test
    void parsesConfiguredCronRetryTimesAndDeadline() {
        CoachScheduleConfig config = CoachScheduleConfig.parse(
                "0 15 5 * * ?", "07:15, 06:45", "08:30");

        assertEquals("0 15 5 * * ?", config.cron());
        assertEquals(List.of(LocalTime.of(6, 45), LocalTime.of(7, 15)), config.retryTimes());
        assertEquals(LocalTime.of(8, 30), config.deadline());
    }

    @Test
    void allowsEmptyRetryTimesAndRetryAtDeadline() {
        CoachScheduleConfig noRetries = CoachScheduleConfig.parse("0 0 6 * * ?", "  ", "08:00");
        assertEquals(List.of(), noRetries.retryTimes());

        CoachScheduleConfig atDeadline = CoachScheduleConfig.parse("0 0 6 * * ?", "08:00", "08:00");
        assertEquals(List.of(LocalTime.of(8, 0)), atDeadline.retryTimes());
    }

    @Test
    void rejectsInvalidScheduleConfiguration() {
        assertInvalid(() -> CoachScheduleConfig.parse(" ", "06:30", "08:00"));
        assertInvalid(() -> CoachScheduleConfig.parse("0 0 6 * * ?", "6:30", "08:00"));
        assertInvalid(() -> CoachScheduleConfig.parse("0 0 6 * * ?", "06:30,", "08:00"));
        assertInvalid(() -> CoachScheduleConfig.parse("0 0 6 * * ?", "06:30,06:30", "08:00"));
        assertInvalid(() -> CoachScheduleConfig.parse("0 0 6 * * ?", "08:01", "08:00"));
        assertInvalid(() -> CoachScheduleConfig.parse("0 0 6 * * ?", "06:30", "8:00"));
        assertInvalid(() -> new CoachScheduleConfig("0 0 6 * * ?", null, LocalTime.of(8, 0)));
        assertInvalid(() -> new CoachScheduleConfig("0 0 6 * * ?", List.of(LocalTime.of(6, 30)), null));
    }

    @Test
    void producerRejectsInvalidScheduleConfigDuringConstruction() {
        assertInvalid(() -> new CoachScheduleConfigProducer("0 0 6 * * ?", "06:30", "not-a-time"));
        assertInvalid(() -> new CoachScheduleConfigProducer("", "06:30", "08:00"));
    }

    @Test
    void producerBuildsValidatedScheduleConfig() {
        CoachScheduleConfigProducer producer = new CoachScheduleConfigProducer(
                "0 30 6 * * ?", "06:45,07:15", "08:15");

        CoachScheduleConfig config = producer.coachScheduleConfig();

        assertEquals("0 30 6 * * ?", config.cron());
        assertEquals(List.of(LocalTime.of(6, 45), LocalTime.of(7, 15)), config.retryTimes());
        assertEquals(LocalTime.of(8, 15), config.deadline());
    }

    private void assertInvalid(Runnable action) {
        assertThrows(IllegalArgumentException.class, action::run);
    }
}
