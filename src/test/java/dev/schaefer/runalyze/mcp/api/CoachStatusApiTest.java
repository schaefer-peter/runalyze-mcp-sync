package dev.schaefer.runalyze.mcp.api;

import dev.schaefer.runalyze.mcp.coach.TrainingScheduler;
import dev.schaefer.runalyze.mcp.config.CoachDataDirectory;
import dev.schaefer.runalyze.mcp.mcp.FakeRunalyzeMcpServer;
import io.quarkus.test.common.QuarkusTestResource;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.QuarkusTestProfile;
import io.quarkus.test.junit.TestProfile;
import jakarta.inject.Inject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Map;
import java.util.Set;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.emptyOrNullString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertFalse;

@QuarkusTest
@QuarkusTestResource(FakeRunalyzeMcpServer.class)
@TestProfile(CoachStatusApiTest.StatusProfile.class)
class CoachStatusApiTest {

    private static final String AUTHORIZATION = "Bearer test-coach-token";

    @Inject
    CoachDataDirectory dataDirectory;

    @Inject
    TrainingScheduler scheduler;

    @Inject
    ControllableTestClock clock;

    @BeforeEach
    void resetState() {
        FakeRunalyzeMcpServer.reset();
        TestDataFiles.deleteAll(dataDirectory);
        clock.reset();
    }

    @Test
    void statusRequiresAuthenticationAndReportsIdlePublishedAndStaleRecommendation() {
        String unauthorised = given()
                .when().get("/api/coach/status")
                .then()
                .statusCode(401)
                .body("code", equalTo("UNAUTHORIZED"))
                .body("correlationId", not(emptyOrNullString()))
                .body("timestamp", equalTo("2026-12-29T05:00:00Z"))
                .extract().asString();
        assertFalse(unauthorised.contains("test-coach-token"));

        given()
                .header("Authorization", AUTHORIZATION)
                .when().get("/api/coach/status")
                .then()
                .statusCode(200)
                .body("today", equalTo("2026-12-29"))
                .body("latestRecommendationDate", nullValue())
                .body("latestRecommendationStale", equalTo(true))
                .body("schedulerState", equalTo("IDLE"))
                .body("pendingRetryDate", nullValue())
                .body("lastFailureCode", nullValue())
                .body("missingRequiredMetrics", empty());

        scheduler.runDailySchedule();

        given()
                .header("Authorization", AUTHORIZATION)
                .when().get("/api/coach/status")
                .then()
                .statusCode(200)
                .body("today", equalTo("2026-12-29"))
                .body("latestRecommendationDate", equalTo("2026-12-29"))
                .body("latestRecommendationStale", equalTo(false))
                .body("schedulerState", equalTo("PUBLISHED"))
                .body("pendingRetryDate", nullValue())
                .body("lastFailureCode", nullValue())
                .body("missingRequiredMetrics", empty());

        clock.setInstant(Instant.parse("2026-12-30T06:00:00Z"));

        given()
                .header("Authorization", AUTHORIZATION)
                .when().get("/api/coach/status")
                .then()
                .statusCode(200)
                .body("today", equalTo("2026-12-30"))
                .body("latestRecommendationDate", equalTo("2026-12-29"))
                .body("latestRecommendationStale", equalTo(true))
                .body("schedulerState", equalTo("PUBLISHED"));
    }

    @Test
    void statusReportsSanitisedFailureCodeWithoutSensitivePayloads() {
        FakeRunalyzeMcpServer.setFailure(FakeRunalyzeMcpServer.Failure.TOOL_ERROR);

        scheduler.runDailySchedule();

        String body = given()
                .header("Authorization", AUTHORIZATION)
                .when().get("/api/coach/status")
                .then()
                .statusCode(200)
                .body("schedulerState", equalTo("FAILED"))
                .body("lastFailureCode", equalTo("GENERATION_FAILED"))
                .body("missingRequiredMetrics", empty())
                .extract().asString();
        assertFalse(body.contains("secret"));
        assertFalse(body.contains("test-token"));
        assertFalse(body.contains("get_sleep_summary"));
    }

    public static class StatusProfile implements QuarkusTestProfile {

        @Override
        public Map<String, String> getConfigOverrides() {
            return Map.of();
        }

        @Override
        public Set<Class<?>> getEnabledAlternatives() {
            return Set.of(ControllableTestClock.class);
        }
    }
}
