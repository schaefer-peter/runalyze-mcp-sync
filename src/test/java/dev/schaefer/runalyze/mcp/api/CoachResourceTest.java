package dev.schaefer.runalyze.mcp.api;

import dev.schaefer.runalyze.mcp.config.CoachDataDirectory;
import dev.schaefer.runalyze.mcp.mcp.FakeRunalyzeMcpServer;
import io.quarkus.test.common.QuarkusTestResource;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.notNullValue;
import static org.junit.jupiter.api.Assertions.assertFalse;

@QuarkusTest
@QuarkusTestResource(FakeRunalyzeMcpServer.class)
class CoachResourceTest {

    @Inject
    CoachDataDirectory dataDirectory;

    @BeforeEach
    void resetFakeMcpServer() {
        FakeRunalyzeMcpServer.reset();
        TestDataFiles.deleteAll(dataDirectory);
    }

    @Test
    void manualTriggerReturnsRecommendationFromFakeRunalyzeMcpServer() {
        given()
                .header("Authorization", "Bearer test-coach-token")
                .when().post("/api/coach/trigger")
                .then()
                .statusCode(200)
                .body("date", equalTo("2026-12-29"))
                .body("readiness", equalTo("MODERATE"))
                .body("readinessScore", equalTo(78))
                .body("readinessSource", equalTo("APP_FORMULA"))
                .body("restDay", equalTo(false))
                .body("summary", notNullValue())
                .body("rationale", hasSize(9))
                .body("rationale", hasItem(containsString("rMSSD 52 ms")))
                .body("rationale", hasItem(containsString("keine medizinische Beratung")))
                .body("rationale", hasItem(containsString("Siebentägiger Schlaftrend")))
                .body("rationale", hasItem(containsString("Siebentägiger HRV-Trend")))
                .body("rationale", hasItem(containsString("Wochenrhythmus: Laufen am Dienstag")))
                .body("rationale", hasItem(containsString("vorläufige Standard-Baseline")))
                .body("components", hasSize(5))
                .body("components[0].component", equalTo("SLEEP"))
                .body("components[0].score", greaterThan(0.0f))
                .body("components[0].configuredWeight", equalTo(0.30f))
                .body("components[0].effectiveWeight", equalTo(0.25f))
                .body("components[0].assessment", containsString("Schlaf:"))
                .body("components[1].component", equalTo("HRV"))
                .body("components[1].assessment", containsString("rMSSD"))
                .body("components[1].effectiveWeight", equalTo(0.29166666f))
                .body("components[2].component", equalTo("TRAINING_LOAD"))
                .body("components[2].assessment", containsString("TSB"))
                .body("components[2].effectiveWeight", equalTo(0.29166666f))
                .body("components[3].component", equalTo("SLEEP_TREND"))
                .body("components[3].score", equalTo(82.1f))
                .body("components[3].configuredWeight", equalTo(0.10f))
                .body("components[3].effectiveWeight", equalTo(0.083333336f))
                .body("components[3].assessment", containsString("Siebentägiger Schlaftrend"))
                .body("components[3].assessment", containsString("5/7"))
                .body("components[4].component", equalTo("HRV_TREND"))
                .body("components[4].score", equalTo(90.0f))
                .body("components[4].configuredWeight", equalTo(0.10f))
                .body("components[4].effectiveWeight", equalTo(0.083333336f))
                .body("components[4].assessment", containsString("Siebentägiger HRV-Trend"))
                .body("components[4].assessment", containsString("6/7"))
                .body("trends", hasSize(2))
                .body("trends[0].component", equalTo("SLEEP_TREND"))
                .body("trends[0].available", equalTo(true))
                .body("trends[0].validDays", equalTo(5))
                .body("trends[0].windowDays", equalTo(7))
                .body("trends[0].minValidDays", equalTo(4))
                .body("trends[0].explanation", containsString("Siebentägiger Schlaftrend"))
                .body("trends[1].component", equalTo("HRV_TREND"))
                .body("trends[1].available", equalTo(true))
                .body("trends[1].validDays", equalTo(6))
                .body("trends[1].explanation", containsString("Siebentägiger HRV-Trend"))
                .body("missingMetrics", empty())
                .body("primarySession.sport", equalTo("RUNNING"))
                .body("primarySession.title", equalTo("Aerober Grundlagenlauf"))
                .body("primarySession.description", containsString("Zone-2-Lauf"))
                .body("primarySession.dose.doseType", equalTo("RUNNING"))
                .body("primarySession.dose.durationMinutes", equalTo(45))
                .body("primarySession.dose.intensity", equalTo("EASY"))
                .body("primarySession.dose.workoutType", equalTo("AEROBIC_BASE"))
                .body("optionalSessions", empty())
                .body("generatedAt", notNullValue());
    }

    @Test
    void toolFailureReturnsSanitisedServiceUnavailableError() {
        FakeRunalyzeMcpServer.setFailure(FakeRunalyzeMcpServer.Failure.TOOL_ERROR);

        String body = given()
                .header("Authorization", "Bearer test-coach-token")
                .when().post("/api/coach/trigger")
                .then()
                .statusCode(503)
                .body("code", equalTo("MCP_UNAVAILABLE"))
                .body("correlationId", notNullValue())
                .body("message", equalTo(null))
                .extract().asString();
        assertFalse(body.contains("secret"));
        assertFalse(body.contains("test-token"));
        assertFalse(body.contains("get_sleep_summary"));
    }
}
