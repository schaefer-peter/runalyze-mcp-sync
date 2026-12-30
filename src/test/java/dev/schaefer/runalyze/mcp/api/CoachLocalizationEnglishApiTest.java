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
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItem;

@QuarkusTest
@QuarkusTestResource(FakeRunalyzeMcpServer.class)
@TestProfile(CoachLocalizationEnglishApiTest.EnglishProfile.class)
class CoachLocalizationEnglishApiTest {

    @Inject
    CoachDataDirectory dataDirectory;

    @BeforeEach
    void resetFakeMcpServer() {
        FakeRunalyzeMcpServer.reset();
        TestDataFiles.deleteAll(dataDirectory);
    }

    @Test
    void configuredEnglishLocaleReturnsEnglishTextAndStableApiEnums() {
        given()
                .header("Authorization", "Bearer test-coach-token")
                .when().post("/api/coach/trigger")
                .then()
                .statusCode(200)
                .body("date", equalTo("2026-12-29"))
                .body("readiness", equalTo("MODERATE"))
                .body("readinessSource", equalTo("APP_FORMULA"))
                .body("summary", containsString("Solid readiness"))
                .body("rationale", hasItem(containsString("Weekly rhythm: RUNNING on TUESDAY")))
                .body("rationale", hasItem(containsString("Seven-day sleep trend")))
                .body("rationale", hasItem(containsString("provisional")))
                .body("rationale", hasItem(containsString("not medical advice")))
                .body("components[0].component", equalTo("SLEEP"))
                .body("components[0].assessment", containsString("Sleep:"))
                .body("primarySession.sport", equalTo("RUNNING"))
                .body("primarySession.title", equalTo("Aerobic base run"))
                .body("primarySession.description", containsString("zone 2"))
                .body("primarySession.dose.doseType", equalTo("RUNNING"))
                .body("primarySession.dose.intensity", equalTo("EASY"))
                .body("primarySession.dose.workoutType", equalTo("AEROBIC_BASE"));
    }

    public static class EnglishProfile implements QuarkusTestProfile {

        @Override
        public Map<String, String> getConfigOverrides() {
            return Map.of("coach.locale", "en");
        }
    }
}
