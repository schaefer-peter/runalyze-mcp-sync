package dev.schaefer.runalyze.mcp.api;

import dev.schaefer.runalyze.mcp.config.CoachDataDirectory;
import dev.schaefer.runalyze.mcp.mcp.FakeRunalyzeMcpServer;
import io.quarkus.test.common.QuarkusTestResource;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.QuarkusTestProfile;
import io.quarkus.test.junit.TestProfile;
import jakarta.inject.Inject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;

@QuarkusTest
@QuarkusTestResource(FakeRunalyzeMcpServer.class)
@TestProfile(CoachResourceTrendCoverageTest.TrendCoverageProfile.class)
class CoachResourceTrendCoverageTest {

    @Inject
    CoachDataDirectory dataDirectory;

    @BeforeEach
    void resetFakeMcpServer() {
        FakeRunalyzeMcpServer.reset();
        TestDataFiles.deleteAll(dataDirectory);
    }

    @Test
    void reportsInsufficientTrendCoverageWithoutBlockingRecommendation() {
        given()
                .header("Authorization", "Bearer test-coach-token")
                .when().post("/api/coach/trigger")
                .then()
                .statusCode(200)
                .body("readiness", equalTo("MODERATE"))
                .body("readinessScore", equalTo(77))
                .body("rationale", hasItem(containsString(
                        "Sleep trend unavailable: 5 of 7 valid nights, minimum 6 required.")))
                .body("rationale", hasItem(containsString("Seven-day HRV trend")))
                .body("components", hasSize(4))
                .body("components[3].component", equalTo("HRV_TREND"))
                .body("trends", hasSize(2))
                .body("trends[0].component", equalTo("SLEEP_TREND"))
                .body("trends[0].available", equalTo(false))
                .body("trends[0].validDays", equalTo(5))
                .body("trends[0].windowDays", equalTo(7))
                .body("trends[0].minValidDays", equalTo(6))
                .body("trends[0].explanation", containsString("5 of 7 valid nights"))
                .body("trends[1].component", equalTo("HRV_TREND"))
                .body("trends[1].available", equalTo(true))
                .body("trends[1].validDays", equalTo(6))
                .body("trends[1].minValidDays", equalTo(6))
                .body("missingMetrics", empty());
    }

    public static class TrendCoverageProfile implements QuarkusTestProfile {

        @Override
        public Map<String, String> getConfigOverrides() {
            return Map.of(
                    "coach.readiness.trend.min-valid-days", "6",
                    "coach.locale", "en");
        }
    }
}
