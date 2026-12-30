package dev.schaefer.runalyze.mcp.api;

import dev.schaefer.runalyze.mcp.config.CoachDataDirectory;
import dev.schaefer.runalyze.mcp.config.WeeklyRhythm;
import dev.schaefer.runalyze.mcp.domain.Sport;
import dev.schaefer.runalyze.mcp.mcp.FakeRunalyzeMcpServer;
import io.quarkus.test.common.QuarkusTestResource;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.QuarkusTestProfile;
import io.quarkus.test.junit.TestProfile;
import jakarta.inject.Inject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.DayOfWeek;
import java.util.Map;
import java.util.Optional;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.hasItem;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@QuarkusTest
@QuarkusTestResource(FakeRunalyzeMcpServer.class)
@TestProfile(WeeklyRhythmConfigBindingTest.CustomRhythmProfile.class)
class WeeklyRhythmConfigBindingTest {

    @Inject
    WeeklyRhythm weeklyRhythm;

    @Inject
    CoachDataDirectory dataDirectory;

    @BeforeEach
    void resetFakeMcpServer() {
        FakeRunalyzeMcpServer.reset();
        TestDataFiles.deleteAll(dataDirectory);
    }

    @Test
    void bindsWeeklyRhythmFromPropertiesAndUsesConfiguredSportThroughApi() {
        assertEquals(Optional.of(Sport.KETTLEBELL), weeklyRhythm.sportFor(DayOfWeek.TUESDAY));
        assertTrue(weeklyRhythm.sportFor(DayOfWeek.FRIDAY).isEmpty());
        assertEquals(Optional.of(Sport.YOGA), weeklyRhythm.sportFor(DayOfWeek.SATURDAY));

        given()
                .header("Authorization", "Bearer test-coach-token")
                .when().post("/api/coach/trigger")
                .then()
                .statusCode(200)
                .body("restDay", equalTo(false))
                .body("primarySession.sport", equalTo("KETTLEBELL"))
                .body("primarySession.dose.doseType", equalTo("KETTLEBELL"))
                .body("primarySession.dose.intensity", equalTo("MODERATE"))
                .body("primarySession.dose.durationMinutes", greaterThan(0))
                .body("primarySession.dose.rounds", greaterThan(0))
                .body("primarySession.dose.workSecondsPerRound", greaterThan(0))
                .body("optionalSessions", empty())
                .body("rationale", hasItem(containsString("Weekly rhythm: KETTLEBELL on TUESDAY")));
    }

    public static class CustomRhythmProfile implements QuarkusTestProfile {

        @Override
        public Map<String, String> getConfigOverrides() {
            return Map.of(
                    "coach.weekly-rhythm.tuesday", "kettlebell",
                    "coach.weekly-rhythm.friday", "rest",
                    "coach.weekly-rhythm.saturday", "yoga",
                    "coach.locale", "en");
        }
    }
}
