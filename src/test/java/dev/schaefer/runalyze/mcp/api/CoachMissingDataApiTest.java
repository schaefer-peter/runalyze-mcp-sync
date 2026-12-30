package dev.schaefer.runalyze.mcp.api;

import dev.schaefer.runalyze.mcp.config.CoachDataDirectory;
import dev.schaefer.runalyze.mcp.domain.ReadinessLevel;
import dev.schaefer.runalyze.mcp.domain.ReadinessSource;
import dev.schaefer.runalyze.mcp.domain.TrainingRecommendation;
import dev.schaefer.runalyze.mcp.storage.LatestRecommendationStore;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.QuarkusTestProfile;
import io.quarkus.test.junit.TestProfile;
import jakarta.inject.Inject;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.emptyOrNullString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertFalse;

@QuarkusTest
@TestProfile(CoachMissingDataApiTest.EmptyDataProfile.class)
class CoachMissingDataApiTest {

    private static final String AUTHORIZATION = "Bearer test-coach-token";

    @Inject
    CoachDataDirectory dataDirectory;

    @AfterAll
    static void stopEmptyServer() {
        EmptyDataProfile.stopServer();
    }

    @BeforeEach
    void resetState() throws IOException {
        Files.deleteIfExists(dataDirectory.path().resolve(LatestRecommendationStore.FILE_NAME));
    }

    @Test
    void missingRequiredDataReturnsConflictAndKeepsStoredRecommendation() {
        TrainingRecommendation previous = new TrainingRecommendation(
                LocalDate.of(2026, 12, 28),
                ReadinessLevel.MODERATE,
                70,
                ReadinessSource.APP_FORMULA,
                false,
                "Previous persisted recommendation",
                List.of("Previous rationale"),
                List.of(),
                List.of(),
                List.of(),
                null,
                null,
                null,
                List.of(),
                Instant.parse("2026-12-28T06:00:00Z"));
        new LatestRecommendationStore(dataDirectory).save(previous);

        String errorBody = given()
                .header("Authorization", AUTHORIZATION)
                .when().post("/api/coach/trigger")
                .then()
                .statusCode(409)
                .body("code", equalTo("MISSING_REQUIRED_METRICS"))
                .body("correlationId", not(emptyOrNullString()))
                .body("message", nullValue())
                .extract().asString();
        assertFalse(errorBody.contains("SLEEP"));
        assertFalse(errorBody.contains("HRV"));
        assertFalse(errorBody.contains("Missing required"));
        assertFalse(errorBody.contains("2026-12-28"));

        given()
                .header("Authorization", AUTHORIZATION)
                .when().get("/api/coach/latest")
                .then()
                .statusCode(200)
                .body("date", equalTo("2026-12-28"))
                .body("summary", equalTo("Previous persisted recommendation"))
                .body("readiness", equalTo("MODERATE"));
    }

    public static class EmptyDataProfile implements QuarkusTestProfile {

        private static final EmptyMetricsMcpServer SERVER = new EmptyMetricsMcpServer();
        private static final Map<String, String> CONFIG = SERVER.start();

        static void stopServer() {
            SERVER.stop();
        }

        @Override
        public Map<String, String> getConfigOverrides() {
            return CONFIG;
        }
    }
}
