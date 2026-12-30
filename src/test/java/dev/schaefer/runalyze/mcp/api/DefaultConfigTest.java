package dev.schaefer.runalyze.mcp.api;

import dev.schaefer.runalyze.mcp.config.CoachLanguage;
import dev.schaefer.runalyze.mcp.config.ReadinessConfig;
import dev.schaefer.runalyze.mcp.config.WeeklyRhythm;
import dev.schaefer.runalyze.mcp.domain.MetricGroup;
import dev.schaefer.runalyze.mcp.domain.Sport;
import dev.schaefer.runalyze.mcp.mcp.McpClient;
import io.quarkus.arc.ClientProxy;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.QuarkusTestProfile;
import io.quarkus.test.junit.TestProfile;
import jakarta.inject.Inject;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@QuarkusTest
@TestProfile(DefaultConfigTest.NoSecretsProfile.class)
class DefaultConfigTest {

    @Inject
    Clock clock;

    @Inject
    McpClient client;

    @Inject
    ReadinessConfig readinessConfig;

    @Inject
    WeeklyRhythm weeklyRhythm;

    @Inject
    CoachLanguage coachLanguage;

    @Test
    void startsWithoutOptionalApiKeyOrFixedClock() {
        assertNotNull(ClientProxy.unwrap(client));
        assertEquals(0.30, readinessConfig.sleepWeight(), 0.0001);
        assertEquals(List.of(MetricGroup.SLEEP, MetricGroup.HRV), readinessConfig.requiredMetrics());
        assertEquals(Optional.of(Sport.KETTLEBELL), weeklyRhythm.sportFor(DayOfWeek.MONDAY));
        assertEquals(Optional.of(Sport.RUNNING), weeklyRhythm.sportFor(DayOfWeek.TUESDAY));
        assertEquals(CoachLanguage.GERMAN, coachLanguage);
        assertTrue(Math.abs(clock.instant().getEpochSecond() - Instant.now().getEpochSecond()) < 60,
                () -> "clock=" + clock.instant() + ", now=" + Instant.now());

        given()
                .header("Authorization", "Bearer test-coach-token")
                .when().post("/api/coach/trigger")
                .then()
                .statusCode(503)
                .body("code", equalTo("MCP_UNAVAILABLE"));
    }

    public static class NoSecretsProfile implements QuarkusTestProfile {

        @Override
        public Map<String, String> getConfigOverrides() {
            return Map.of(
                    "runalyze.mcp.url", "http://127.0.0.1:1/mcp",
                    "runalyze.mcp.api-key", "",
                    "runalyze.mcp.connect-timeout-ms", "500",
                    "runalyze.mcp.request-timeout-ms", "1000",
                    "coach.clock.fixed-instant", "");
        }
    }
}
