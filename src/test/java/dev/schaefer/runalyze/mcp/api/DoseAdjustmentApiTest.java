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
import static org.hamcrest.Matchers.nullValue;

@QuarkusTest
@QuarkusTestResource(FakeRunalyzeMcpServer.class)
@TestProfile(DoseAdjustmentApiTest.LowReadinessProfile.class)
class DoseAdjustmentApiTest {

    @Inject
    CoachDataDirectory dataDirectory;

    @BeforeEach
    void resetFakeMcpServer() {
        FakeRunalyzeMcpServer.reset();
        TestDataFiles.deleteAll(dataDirectory);
    }

    @Test
    void lowReadinessReductionExposesBaselineDoseAdjustedDoseAndStructuredReasons() {
        given()
                .header("Authorization", "Bearer test-coach-token")
                .when().post("/api/coach/trigger")
                .then()
                .statusCode(200)
                .body("readiness", equalTo("LOW"))
                .body("restDay", equalTo(false))
                .body("primarySession.sport", equalTo("RUNNING"))
                .body("primarySession.baselineDose.doseType", equalTo("RUNNING"))
                .body("primarySession.baselineDose.durationMinutes", equalTo(45))
                .body("primarySession.baselineDose.intensity", equalTo("EASY"))
                .body("primarySession.baselineDose.workoutType", equalTo("AEROBIC_BASE"))
                .body("primarySession.dose.doseType", equalTo("RUNNING"))
                .body("primarySession.dose.durationMinutes", equalTo(25))
                .body("primarySession.dose.intensity", equalTo("RECOVERY"))
                .body("primarySession.dose.workoutType", equalTo("RECOVERY"))
                .body("primarySession.adjustmentReasons", hasSize(1))
                .body("primarySession.adjustmentReasons[0].code", equalTo("LOW_READINESS_REDUCED_DOSE"))
                .body("primarySession.adjustmentReasons[0].explanation", containsString("Geringe Bereitschaft"))
                .body("primarySession.adjustmentReasons[0].explanation", containsString("45"))
                .body("primarySession.adjustmentReasons[0].explanation", containsString("25"))
                .body("omittedSession", nullValue())
                .body("optionalSessions", empty())
                .body("rationale", hasItem(containsString("Geringe Bereitschaft: Laufen-Dosis")));
    }

    public static class LowReadinessProfile implements QuarkusTestProfile {

        @Override
        public Map<String, String> getConfigOverrides() {
            return Map.of(
                    "coach.readiness.threshold.high", "99",
                    "coach.readiness.threshold.moderate", "90");
        }
    }
}
