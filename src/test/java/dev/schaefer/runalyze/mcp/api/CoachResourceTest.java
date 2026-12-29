package dev.schaefer.runalyze.mcp.api;

import io.quarkus.test.junit.QuarkusTest;
import org.junit.jupiter.api.Test;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.notNullValue;

@QuarkusTest
class CoachResourceTest {

    @Test
    void manualTriggerReturnsRecommendation() {
        given()
                .when().post("/api/coach/trigger")
                .then()
                .statusCode(200)
                .body("date", notNullValue())
                .body("readiness", equalTo("UNKNOWN"))
                .body("readinessScore", equalTo(50))
                .body("summary", notNullValue())
                .body("rationale", hasSize(1))
                .body("sessions", hasSize(3))
                .body("generatedAt", notNullValue());
    }
}
