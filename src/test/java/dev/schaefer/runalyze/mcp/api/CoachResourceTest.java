package dev.schaefer.runalyze.mcp.api;

import dev.schaefer.runalyze.mcp.mcp.FakeRunalyzeMcpServer;
import io.quarkus.test.common.QuarkusTestResource;
import io.quarkus.test.junit.QuarkusTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.notNullValue;

@QuarkusTest
@QuarkusTestResource(FakeRunalyzeMcpServer.class)
class CoachResourceTest {

    @BeforeEach
    void resetFakeMcpServer() {
        FakeRunalyzeMcpServer.reset();
    }

    @Test
    void manualTriggerReturnsRecommendationFromFakeRunalyzeMcpServer() {
        given()
                .when().post("/api/coach/trigger")
                .then()
                .statusCode(200)
                .body("date", equalTo("2026-12-29"))
                .body("readiness", equalTo("MODERATE"))
                .body("readinessScore", equalTo(76))
                .body("summary", notNullValue())
                .body("rationale", hasSize(4))
                .body("rationale", hasItem(containsString("rMSSD 52 ms")))
                .body("sessions", hasSize(3))
                .body("generatedAt", notNullValue());
    }

    @Test
    void toolFailureReturnsSanitisedServiceUnavailableError() {
        FakeRunalyzeMcpServer.setFailure(FakeRunalyzeMcpServer.Failure.TOOL_ERROR);

        given()
                .when().post("/api/coach/trigger")
                .then()
                .statusCode(503)
                .body("code", equalTo("MCP_UNAVAILABLE"))
                .body("message", equalTo("Runalyze MCP tool 'get_sleep_summary' returned an error"))
                .body("message", not(containsString("secret")))
                .body("message", not(containsString("test-token")));
    }
}
