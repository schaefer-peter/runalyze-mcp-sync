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
@TestProfile(DoseAdjustmentOmissionApiTest.OmitLowReadinessProfile.class)
class DoseAdjustmentOmissionApiTest {

    @Inject
    CoachDataDirectory dataDirectory;

    @BeforeEach
    void resetFakeMcpServer() {
        FakeRunalyzeMcpServer.reset();
        TestDataFiles.deleteAll(dataDirectory);
    }

    @Test
    void lowReadinessOmissionKeepsRestDayFalseAndExposesStructuredOmission() {
        given()
                .header("Authorization", "Bearer test-coach-token")
                .when().post("/api/coach/trigger")
                .then()
                .statusCode(200)
                .body("readiness", equalTo("LOW"))
                .body("restDay", equalTo(false))
                .body("primarySession", nullValue())
                .body("optionalSessions", empty())
                .body("omittedSession.sport", equalTo("RUNNING"))
                .body("omittedSession.baselineDose.doseType", equalTo("RUNNING"))
                .body("omittedSession.baselineDose.durationMinutes", equalTo(45))
                .body("omittedSession.baselineDose.intensity", equalTo("EASY"))
                .body("omittedSession.adjustmentReasons", hasSize(1))
                .body("omittedSession.adjustmentReasons[0].code",
                        equalTo("LOW_READINESS_OMITTED_SESSION"))
                .body("omittedSession.adjustmentReasons[0].explanation", containsString("omitted"))
                .body("omittedSession.adjustmentReasons[0].explanation", containsString("RUNNING"))
                .body("omittedSession.adjustmentReasons[0].explanation", containsString("45"))
                .body("summary", containsString("omitted"))
                .body("rationale", hasItem(containsString("omitted the RUNNING session")));
    }

    public static class OmitLowReadinessProfile implements QuarkusTestProfile {

        @Override
        public Map<String, String> getConfigOverrides() {
            return Map.of(
                    "coach.readiness.threshold.high", "99",
                    "coach.readiness.threshold.moderate", "90",
                    "coach.dose-adjustment.low-readiness-action", "omit",
                    "coach.locale", "en");
        }
    }
}
