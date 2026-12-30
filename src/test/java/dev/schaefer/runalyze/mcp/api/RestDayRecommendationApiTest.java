package dev.schaefer.runalyze.mcp.api;

import dev.schaefer.runalyze.mcp.mcp.FakeRunalyzeMcpServer;
import io.quarkus.test.common.QuarkusTestResource;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.QuarkusTestProfile;
import io.quarkus.test.junit.TestProfile;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;

@QuarkusTest
@QuarkusTestResource(FakeRunalyzeMcpServer.class)
@TestProfile(RestDayRecommendationApiTest.RestDayProfile.class)
class RestDayRecommendationApiTest {

    @BeforeEach
    void resetFakeMcpServer() {
        FakeRunalyzeMcpServer.reset();
    }

    @Test
    void configuredRestDayProducesRestDayRecommendationWithReadinessAndRationale() {
        given()
                .header("Authorization", "Bearer test-coach-token")
                .when().post("/api/coach/trigger")
                .then()
                .statusCode(200)
                .body("date", equalTo("2026-12-29"))
                .body("restDay", equalTo(true))
                .body("primarySession", nullValue())
                .body("optionalSessions", empty())
                .body("readiness", equalTo("MODERATE"))
                .body("readinessScore", equalTo(78))
                .body("readinessSource", equalTo("APP_FORMULA"))
                .body("summary", containsString("Rest day"))
                .body("rationale", hasItem(containsString("Weekly rhythm: rest day on TUESDAY")))
                .body("rationale", hasItem(containsString("rMSSD 52 ms")))
                .body("components", hasSize(5));
    }

    public static class RestDayProfile implements QuarkusTestProfile {

        @Override
        public Map<String, String> getConfigOverrides() {
            return Map.of("coach.weekly-rhythm.tuesday", "rest");
        }
    }
}
