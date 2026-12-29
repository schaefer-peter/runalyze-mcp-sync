package dev.schaefer.runalyze.mcp.api;

import io.quarkus.test.junit.QuarkusTest;
import org.junit.jupiter.api.Test;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.notNullValue;

@QuarkusTest
class HealthResourceTest {

    @Test
    void healthEndpointReportsUp() {
        given()
                .when().get("/api/health")
                .then()
                .statusCode(200)
                .body("status", equalTo("UP"))
                .body("service", equalTo("runalyze-mcp-sync"))
                .body("version", notNullValue())
                .body("timestamp", notNullValue());
    }
}
