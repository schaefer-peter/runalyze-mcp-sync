package dev.schaefer.runalyze.mcp.coach;

import dev.schaefer.runalyze.mcp.config.CoachScheduleConfig;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.QuarkusTestProfile;
import io.quarkus.test.junit.TestProfile;
import jakarta.inject.Inject;
import org.junit.jupiter.api.Test;

import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

@QuarkusTest
@TestProfile(CoachScheduleConfigBindingTest.CustomScheduleProfile.class)
class CoachScheduleConfigBindingTest {

    @Inject
    CoachScheduleConfig scheduleConfig;

    @Inject
    ZoneId zoneId;

    @Test
    void bindsScheduleConfigurationAndTimezoneFromProperties() {
        assertEquals("0 15 5 * * ?", scheduleConfig.cron());
        assertEquals(List.of(LocalTime.of(5, 45), LocalTime.of(6, 15)), scheduleConfig.retryTimes());
        assertEquals(LocalTime.of(6, 30), scheduleConfig.deadline());
        assertEquals(ZoneId.of("America/New_York"), zoneId);
    }

    public static class CustomScheduleProfile implements QuarkusTestProfile {

        @Override
        public Map<String, String> getConfigOverrides() {
            return Map.of(
                    "coach.timezone", "America/New_York",
                    "coach.schedule.cron", "0 15 5 * * ?",
                    "coach.schedule.retry-times", "05:45,06:15",
                    "coach.schedule.deadline", "06:30");
        }
    }
}
