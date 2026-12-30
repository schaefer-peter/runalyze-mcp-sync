package dev.schaefer.runalyze.mcp.api;

import dev.schaefer.runalyze.mcp.config.CoachDataDirectory;
import dev.schaefer.runalyze.mcp.domain.AdjustmentReason;
import dev.schaefer.runalyze.mcp.domain.AdjustmentReasonCode;
import dev.schaefer.runalyze.mcp.domain.Intensity;
import dev.schaefer.runalyze.mcp.domain.KettlebellDose;
import dev.schaefer.runalyze.mcp.domain.ReadinessLevel;
import dev.schaefer.runalyze.mcp.domain.ReadinessSource;
import dev.schaefer.runalyze.mcp.domain.SessionSuggestion;
import dev.schaefer.runalyze.mcp.domain.Sport;
import dev.schaefer.runalyze.mcp.domain.TrainingRecommendation;
import dev.schaefer.runalyze.mcp.mcp.FakeRunalyzeMcpServer;
import dev.schaefer.runalyze.mcp.storage.LatestRecommendationStore;
import io.quarkus.test.common.QuarkusTestResource;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.emptyOrNullString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@QuarkusTest
@QuarkusTestResource(FakeRunalyzeMcpServer.class)
class CoachAuthAndLatestApiTest {

    private static final String TOKEN = "test-coach-token";
    private static final String AUTHORIZATION = "Bearer " + TOKEN;

    @Inject
    CoachDataDirectory dataDirectory;

    @BeforeEach
    void resetState() {
        FakeRunalyzeMcpServer.reset();
        TestDataFiles.deleteAll(dataDirectory);
    }

    @Test
    void healthEndpointRemainsOpenWithoutAuthentication() {
        given()
                .when().get("/api/health")
                .then()
                .statusCode(200)
                .body("status", equalTo("UP"));

        given()
                .header("Authorization", "Bearer wrong-token")
                .when().get("/api/health")
                .then()
                .statusCode(200)
                .body("status", equalTo("UP"));
    }

    @Test
    void coachEndpointsRejectMissingInvalidOrWrongSchemeBearerToken() {
        String missingBody = given()
                .when().get("/api/coach/latest")
                .then()
                .statusCode(401)
                .body("code", equalTo("UNAUTHORIZED"))
                .body("correlationId", not(emptyOrNullString()))
                .body("message", nullValue())
                .extract().asString();
        assertFalse(missingBody.contains(TOKEN));

        given()
                .header("Authorization", "Bearer wrong-token")
                .when().post("/api/coach/trigger")
                .then()
                .statusCode(401)
                .body("code", equalTo("UNAUTHORIZED"))
                .body("correlationId", not(emptyOrNullString()))
                .body("message", nullValue());

        given()
                .header("Authorization", "Basic " + TOKEN)
                .when().get("/api/coach/latest")
                .then()
                .statusCode(401)
                .body("code", equalTo("UNAUTHORIZED"))
                .body("correlationId", not(emptyOrNullString()));
    }

    @Test
    void latestEndpointReturnsNotFoundWhenNoRecommendationIsStored() {
        given()
                .header("Authorization", AUTHORIZATION)
                .when().get("/api/coach/latest")
                .then()
                .statusCode(404)
                .body("code", equalTo("RECOMMENDATION_NOT_FOUND"))
                .body("correlationId", not(emptyOrNullString()))
                .body("message", nullValue());
    }

    @Test
    void manualTriggerPersistsRecommendationReturnedByLatestEndpoint() {
        given()
                .header("Authorization", AUTHORIZATION)
                .when().post("/api/coach/trigger")
                .then()
                .statusCode(200)
                .body("date", equalTo("2026-12-29"))
                .body("readiness", equalTo("MODERATE"))
                .body("readinessScore", equalTo(78));

        given()
                .header("Authorization", AUTHORIZATION)
                .when().get("/api/coach/latest")
                .then()
                .statusCode(200)
                .body("date", equalTo("2026-12-29"))
                .body("readiness", equalTo("MODERATE"))
                .body("readinessScore", equalTo(78))
                .body("rationale", hasItem(containsString("keine medizinische Beratung")))
                .body("readinessSource", equalTo("APP_FORMULA"))
                .body("primarySession.sport", equalTo("RUNNING"))
                .body("primarySession.dose.doseType", equalTo("RUNNING"))
                .body("primarySession.baselineDose.doseType", equalTo("RUNNING"))
                .body("primarySession.adjustmentReasons", empty())
                .body("omittedSession", nullValue())
                .body("optionalSessions", empty())
                .body("generatedAt", notNullValue());

        assertTrue(Files.exists(dataDirectory.path().resolve(LatestRecommendationStore.FILE_NAME)));
    }

    @Test
    void latestEndpointReadsPreviouslyPersistedRecommendationWithTransparencyData() {
        TrainingRecommendation persisted = new TrainingRecommendation(
                LocalDate.of(2026, 12, 28),
                ReadinessLevel.LOW,
                42,
                ReadinessSource.APP_FORMULA,
                false,
                "Previously persisted recommendation",
                List.of("Persisted rationale"),
                List.of(),
                List.of(),
                List.of(),
                new SessionSuggestion(
                        Sport.KETTLEBELL,
                        "Kettlebell strength circuit",
                        "Swings and carries.",
                        new KettlebellDose(20, Intensity.EASY, 3, 200),
                        new KettlebellDose(25, Intensity.MODERATE, 4, 240),
                        List.of(new AdjustmentReason(
                                AdjustmentReasonCode.LOW_READINESS_REDUCED_DOSE,
                                "Low readiness: reduced KETTLEBELL dose from 25 min to 20 min."))),
                null,
                null,
                List.of(),
                Instant.parse("2026-12-28T06:00:00Z"));
        new LatestRecommendationStore(dataDirectory).save(persisted);

        given()
                .header("Authorization", AUTHORIZATION)
                .when().get("/api/coach/latest")
                .then()
                .statusCode(200)
                .body("date", equalTo("2026-12-28"))
                .body("summary", equalTo("Previously persisted recommendation"))
                .body("primarySession.dose.doseType", equalTo("KETTLEBELL"))
                .body("primarySession.dose.durationMinutes", equalTo(20))
                .body("primarySession.dose.rounds", equalTo(3))
                .body("primarySession.baselineDose.doseType", equalTo("KETTLEBELL"))
                .body("primarySession.baselineDose.durationMinutes", equalTo(25))
                .body("primarySession.adjustmentReasons[0].code",
                        equalTo("LOW_READINESS_REDUCED_DOSE"))
                .body("optionalSessions", empty());
    }

    @Test
    void integrationFailuresReturnSanitised503AndKeepStoredRecommendation() {
        given()
                .header("Authorization", AUTHORIZATION)
                .when().post("/api/coach/trigger")
                .then()
                .statusCode(200);
        String storedBefore = given()
                .header("Authorization", AUTHORIZATION)
                .when().get("/api/coach/latest")
                .then()
                .statusCode(200)
                .extract().asString();

        FakeRunalyzeMcpServer.setFailure(FakeRunalyzeMcpServer.Failure.TOOL_ERROR);
        String toolErrorBody = given()
                .header("Authorization", AUTHORIZATION)
                .when().post("/api/coach/trigger")
                .then()
                .statusCode(503)
                .body("code", equalTo("MCP_UNAVAILABLE"))
                .body("correlationId", not(emptyOrNullString()))
                .body("message", nullValue())
                .extract().asString();
        assertFalse(toolErrorBody.contains("secret"));
        assertFalse(toolErrorBody.contains(TOKEN));
        assertFalse(toolErrorBody.contains("get_sleep_summary"));
        assertFalse(toolErrorBody.contains("Runalyze MCP"));
        assertEquals(storedBefore, latestBody());

        FakeRunalyzeMcpServer.setFailure(FakeRunalyzeMcpServer.Failure.AUTH);
        String authErrorBody = given()
                .header("Authorization", AUTHORIZATION)
                .when().post("/api/coach/trigger")
                .then()
                .statusCode(503)
                .body("code", equalTo("MCP_UNAVAILABLE"))
                .body("correlationId", not(emptyOrNullString()))
                .body("message", nullValue())
                .extract().asString();
        assertFalse(authErrorBody.contains("secret-auth-body"));
        assertFalse(authErrorBody.contains(TOKEN));
        assertEquals(storedBefore, latestBody());
    }

    private String latestBody() {
        return given()
                .header("Authorization", AUTHORIZATION)
                .when().get("/api/coach/latest")
                .then()
                .statusCode(200)
                .extract().asString();
    }
}
