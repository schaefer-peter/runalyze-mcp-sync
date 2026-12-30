package dev.schaefer.runalyze.mcp.api;

import dev.schaefer.runalyze.mcp.config.CoachDataDirectory;
import dev.schaefer.runalyze.mcp.storage.LatestRecommendationStore;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.QuarkusTestProfile;
import io.quarkus.test.junit.TestProfile;
import jakarta.inject.Inject;
import org.junit.jupiter.api.AfterAll;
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
import static org.junit.jupiter.api.Assertions.assertTrue;

@QuarkusTest
@TestProfile(CoachRestDayMissingDataApiTest.RestDayEmptyDataProfile.class)
class CoachRestDayMissingDataApiTest {

    private static final String AUTHORIZATION = "Bearer test-coach-token";

    @Inject
    CoachDataDirectory dataDirectory;

    @AfterAll
    static void stopEmptyServer() {
        RestDayEmptyDataProfile.stopServer();
    }

    @BeforeEach
    void resetState() {
        TestDataFiles.deleteAll(dataDirectory);
    }

    @Test
    void restDayWithMissingRequiredMetricsPublishesRestDayRecommendation() {
        given()
                .header("Authorization", AUTHORIZATION)
                .when().post("/api/coach/trigger")
                .then()
                .statusCode(200)
                .body("date", equalTo("2026-12-29"))
                .body("restDay", equalTo(true))
                .body("readiness", equalTo("UNKNOWN"))
                .body("primarySession", nullValue())
                .body("omittedSession", nullValue())
                .body("optionalSessions", empty())
                .body("missingMetrics", hasSize(4))
                .body("missingMetrics", hasItem("SLEEP"))
                .body("missingMetrics", hasItem("HRV"))
                .body("summary", containsString("Rest day"))
                .body("rationale", hasItem(containsString("Weekly rhythm: rest day on TUESDAY")))
                .body("rationale", hasItem(containsString("not medical advice")));

        given()
                .header("Authorization", AUTHORIZATION)
                .when().get("/api/coach/latest")
                .then()
                .statusCode(200)
                .body("restDay", equalTo(true))
                .body("readiness", equalTo("UNKNOWN"));
        assertTrue(java.nio.file.Files.exists(
                dataDirectory.path().resolve(LatestRecommendationStore.FILE_NAME)));
    }

    public static class RestDayEmptyDataProfile implements QuarkusTestProfile {

        private static final EmptyMetricsMcpServer SERVER = new EmptyMetricsMcpServer();
        private static final Map<String, String> CONFIG = SERVER.start();

        static void stopServer() {
            SERVER.stop();
        }

        @Override
        public Map<String, String> getConfigOverrides() {
            return Map.of(
                    "runalyze.mcp.url", CONFIG.get("runalyze.mcp.url"),
                    "runalyze.mcp.api-key", "test-token",
                    "coach.timezone", "Europe/Berlin",
                    "coach.clock.fixed-instant", "2026-12-29T06:00:00Z",
                    "coach.weekly-rhythm.tuesday", "rest",
                    "coach.locale", "en");
        }
    }
}
