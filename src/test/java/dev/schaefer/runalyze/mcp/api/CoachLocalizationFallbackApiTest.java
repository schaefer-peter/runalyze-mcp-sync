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
@TestProfile(CoachLocalizationFallbackApiTest.UnsupportedLocaleProfile.class)
class CoachLocalizationFallbackApiTest {

    @Inject
    CoachDataDirectory dataDirectory;

    @BeforeEach
    void resetFakeMcpServer() {
        FakeRunalyzeMcpServer.reset();
        TestDataFiles.deleteAll(dataDirectory);
    }

    @Test
    void unsupportedConfiguredLocaleFallsBackToEnglishText() {
        given()
                .header("Authorization", "Bearer test-coach-token")
                .when().post("/api/coach/trigger")
                .then()
                .statusCode(200)
                .body("readiness", equalTo("MODERATE"))
                .body("summary", containsString("Solid readiness"))
                .body("rationale", hasItem(containsString("Weekly rhythm: RUNNING on TUESDAY")))
                .body("primarySession.title", equalTo("Aerobic base run"))
                .body("primarySession.sport", equalTo("RUNNING"));
    }

    public static class UnsupportedLocaleProfile implements QuarkusTestProfile {

        @Override
        public Map<String, String> getConfigOverrides() {
            return Map.of("coach.locale", "fr");
        }
    }
}
