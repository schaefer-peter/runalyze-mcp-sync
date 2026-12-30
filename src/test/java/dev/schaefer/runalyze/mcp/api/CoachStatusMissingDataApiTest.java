package dev.schaefer.runalyze.mcp.api;

import dev.schaefer.runalyze.mcp.coach.TrainingScheduler;
import dev.schaefer.runalyze.mcp.config.CoachDataDirectory;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.QuarkusTestProfile;
import io.quarkus.test.junit.TestProfile;
import jakarta.inject.Inject;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Map;
import java.util.Set;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.nullValue;

@QuarkusTest
@TestProfile(CoachStatusMissingDataApiTest.StatusMissingDataProfile.class)
class CoachStatusMissingDataApiTest {

    private static final String AUTHORIZATION = "Bearer test-coach-token";

    @Inject
    CoachDataDirectory dataDirectory;

    @Inject
    TrainingScheduler scheduler;

    @Inject
    ControllableTestClock clock;

    @AfterAll
    static void stopEmptyServer() {
        StatusMissingDataProfile.stopServer();
    }

    @BeforeEach
    void resetState() {
        TestDataFiles.deleteAll(dataDirectory);
        clock.reset();
    }

    @Test
    void statusReportsPendingRetryThenDeadlineExceededWithMissingGroups() {
        scheduler.runDailySchedule();

        given()
                .header("Authorization", AUTHORIZATION)
                .when().get("/api/coach/status")
                .then()
                .statusCode(200)
                .body("latestRecommendationDate", nullValue())
                .body("latestRecommendationStale", equalTo(true))
                .body("schedulerState", equalTo("PENDING_RETRY"))
                .body("pendingRetryDate", equalTo("2026-12-29"))
                .body("nextRetryAt", equalTo("2026-12-29T05:30:00Z"))
                .body("deadlineExceededDate", nullValue())
                .body("lastAttemptAt", equalTo("2026-12-29T05:00:00Z"))
                .body("lastFailureCode", equalTo("MISSING_REQUIRED_METRICS"))
                .body("missingRequiredMetrics", hasItem("SLEEP"))
                .body("missingRequiredMetrics", hasItem("HRV"));

        clock.setInstant(Instant.parse("2026-12-29T05:30:00Z"));
        scheduler.processScheduledRetries();

        given()
                .header("Authorization", AUTHORIZATION)
                .when().get("/api/coach/status")
                .then()
                .statusCode(200)
                .body("schedulerState", equalTo("PENDING_RETRY"))
                .body("pendingRetryDate", equalTo("2026-12-29"))
                .body("nextRetryAt", equalTo("2026-12-29T06:00:00Z"))
                .body("lastAttemptAt", equalTo("2026-12-29T05:30:00Z"))
                .body("lastFailureCode", equalTo("MISSING_REQUIRED_METRICS"));

        clock.setInstant(Instant.parse("2026-12-29T07:01:00Z"));
        scheduler.processScheduledRetries();

        given()
                .header("Authorization", AUTHORIZATION)
                .when().get("/api/coach/status")
                .then()
                .statusCode(200)
                .body("latestRecommendationDate", nullValue())
                .body("latestRecommendationStale", equalTo(true))
                .body("schedulerState", equalTo("DEADLINE_EXCEEDED"))
                .body("pendingRetryDate", nullValue())
                .body("deadlineExceededDate", equalTo("2026-12-29"))
                .body("lastFailureCode", equalTo("MISSING_REQUIRED_METRICS"))
                .body("missingRequiredMetrics", hasItem("SLEEP"))
                .body("missingRequiredMetrics", hasItem("HRV"));
    }

    public static class StatusMissingDataProfile implements QuarkusTestProfile {

        private static final EmptyMetricsMcpServer SERVER = new EmptyMetricsMcpServer();
        private static final Map<String, String> CONFIG = SERVER.start();

        static void stopServer() {
            SERVER.stop();
        }

        @Override
        public Map<String, String> getConfigOverrides() {
            return CONFIG;
        }

        @Override
        public Set<Class<?>> getEnabledAlternatives() {
            return Set.of(ControllableTestClock.class);
        }
    }
}
