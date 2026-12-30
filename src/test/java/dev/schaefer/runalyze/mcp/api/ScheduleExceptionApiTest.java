package dev.schaefer.runalyze.mcp.api;

import dev.schaefer.runalyze.mcp.config.CoachDataDirectory;
import dev.schaefer.runalyze.mcp.domain.ScheduleExceptionEntry;
import dev.schaefer.runalyze.mcp.domain.Sport;
import dev.schaefer.runalyze.mcp.mcp.FakeRunalyzeMcpServer;
import dev.schaefer.runalyze.mcp.storage.JsonScheduleExceptionStore;
import io.quarkus.test.common.QuarkusTestResource;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.QuarkusTestProfile;
import io.quarkus.test.junit.TestProfile;
import io.restassured.http.ContentType;
import jakarta.inject.Inject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.Map;
import java.util.Optional;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.emptyOrNullString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@QuarkusTest
@QuarkusTestResource(FakeRunalyzeMcpServer.class)
@TestProfile(ScheduleExceptionApiTest.EnglishProfile.class)
class ScheduleExceptionApiTest {

    private static final String TOKEN = "test-coach-token";
    private static final String AUTHORIZATION = "Bearer " + TOKEN;
    private static final String TODAY = "2026-12-29";
    private static final String TOMORROW = "2026-12-30";
    private static final String DAY_AFTER = "2026-12-31";
    private static final String REST_DAY = "2027-01-01";

    @Inject
    CoachDataDirectory dataDirectory;

    @BeforeEach
    void resetState() {
        FakeRunalyzeMcpServer.reset();
        TestDataFiles.deleteAll(dataDirectory);
    }

    @AfterEach
    void cleanUp() {
        TestDataFiles.deleteAll(dataDirectory);
    }

    @Test
    void exceptionEndpointsRequireAuthenticationAndReturnSanitisedErrors() {
        String missingBody = given()
                .contentType(ContentType.JSON)
                .body(Map.of("outcome", "SKIP"))
                .when().put("/api/coach/exceptions/" + TODAY)
                .then()
                .statusCode(401)
                .body("code", equalTo("UNAUTHORIZED"))
                .body("correlationId", not(emptyOrNullString()))
                .body("message", nullValue())
                .extract().asString();
        assertFalse(missingBody.contains(TOKEN));

        given()
                .header("Authorization", "Bearer wrong-token")
                .when().get("/api/coach/exceptions")
                .then()
                .statusCode(401)
                .body("code", equalTo("UNAUTHORIZED"))
                .body("correlationId", not(emptyOrNullString()));

        given()
                .header("Authorization", "Bearer wrong-token")
                .when().delete("/api/coach/exceptions/" + TODAY)
                .then()
                .statusCode(401)
                .body("code", equalTo("UNAUTHORIZED"))
                .body("correlationId", not(emptyOrNullString()));
    }

    @Test
    void setListGetReplaceAndClearExceptionsPersistAcrossStoreRestart() {
        given()
                .header("Authorization", AUTHORIZATION)
                .contentType(ContentType.JSON)
                .body(Map.of("outcome", "SKIP"))
                .when().put("/api/coach/exceptions/" + TODAY)
                .then()
                .statusCode(200)
                .body("date", equalTo(TODAY))
                .body("outcome", equalTo("SKIP"))
                .body("targetDate", nullValue())
                .body("sport", nullValue());

        JsonScheduleExceptionStore restartedStore =
                new JsonScheduleExceptionStore(dataDirectory);
        assertEquals(Optional.of(ScheduleExceptionEntry.skip(LocalDate.parse(TODAY))),
                restartedStore.find(LocalDate.parse(TODAY)));

        given()
                .header("Authorization", AUTHORIZATION)
                .when().get("/api/coach/exceptions/" + TODAY)
                .then()
                .statusCode(200)
                .body("outcome", equalTo("SKIP"));

        given()
                .header("Authorization", AUTHORIZATION)
                .when().get("/api/coach/exceptions")
                .then()
                .statusCode(200)
                .body("$", hasSize(1))
                .body("[0].date", equalTo(TODAY))
                .body("[0].outcome", equalTo("SKIP"));

        given()
                .header("Authorization", AUTHORIZATION)
                .contentType(ContentType.JSON)
                .body(Map.of("outcome", "SUBSTITUTE", "sport", "yoga"))
                .when().put("/api/coach/exceptions/" + TODAY)
                .then()
                .statusCode(200)
                .body("date", equalTo(TODAY))
                .body("outcome", equalTo("SUBSTITUTE"))
                .body("sport", equalTo("YOGA"));

        assertEquals(Optional.of(ScheduleExceptionEntry.substitute(LocalDate.parse(TODAY), Sport.YOGA)),
                restartedStore.find(LocalDate.parse(TODAY)));

        given()
                .header("Authorization", AUTHORIZATION)
                .contentType(ContentType.JSON)
                .body(Map.of("outcome", "MOVE", "targetDate", REST_DAY))
                .when().put("/api/coach/exceptions/" + TODAY)
                .then()
                .statusCode(200)
                .body("date", equalTo(TODAY))
                .body("outcome", equalTo("MOVE"))
                .body("targetDate", equalTo(REST_DAY))
                .body("sport", nullValue());

        given()
                .header("Authorization", AUTHORIZATION)
                .when().delete("/api/coach/exceptions/" + TODAY)
                .then()
                .statusCode(204)
                .body(emptyOrNullString());

        assertTrue(restartedStore.find(LocalDate.parse(TODAY)).isEmpty());
        given()
                .header("Authorization", AUTHORIZATION)
                .when().get("/api/coach/exceptions/" + TODAY)
                .then()
                .statusCode(404)
                .body("code", equalTo("SCHEDULE_EXCEPTION_NOT_FOUND"))
                .body("correlationId", not(emptyOrNullString()))
                .body("message", nullValue());
        given()
                .header("Authorization", AUTHORIZATION)
                .when().delete("/api/coach/exceptions/" + TODAY)
                .then()
                .statusCode(404)
                .body("code", equalTo("SCHEDULE_EXCEPTION_NOT_FOUND"));
    }

    @Test
    void skipExceptionIsRespectedByRecommendationAndClearingRestoresNormalPlan() {
        given()
                .header("Authorization", AUTHORIZATION)
                .contentType(ContentType.JSON)
                .body(Map.of("outcome", "SKIP"))
                .when().put("/api/coach/exceptions/" + TODAY)
                .then()
                .statusCode(200);

        given()
                .header("Authorization", AUTHORIZATION)
                .when().post("/api/coach/trigger")
                .then()
                .statusCode(200)
                .body("date", equalTo(TODAY))
                .body("restDay", equalTo(false))
                .body("primarySession", nullValue())
                .body("omittedSession", nullValue())
                .body("optionalSessions", empty())
                .body("scheduleDeviation.outcome", equalTo("SKIP"))
                .body("scheduleDeviation.exceptionDate", equalTo(TODAY))
                .body("scheduleDeviation.sourceSport", equalTo("RUNNING"))
                .body("scheduleDeviation.effectiveSport", nullValue())
                .body("summary", containsString("skipped"))
                .body("rationale", hasItem(containsString("skipped the RUNNING session")));

        given()
                .header("Authorization", AUTHORIZATION)
                .when().get("/api/coach/latest")
                .then()
                .statusCode(200)
                .body("primarySession", nullValue())
                .body("scheduleDeviation.outcome", equalTo("SKIP"));

        given()
                .header("Authorization", AUTHORIZATION)
                .when().delete("/api/coach/exceptions/" + TODAY)
                .then()
                .statusCode(204);

        given()
                .header("Authorization", AUTHORIZATION)
                .when().post("/api/coach/trigger")
                .then()
                .statusCode(200)
                .body("primarySession.sport", equalTo("RUNNING"))
                .body("scheduleDeviation", nullValue())
                .body("rationale", hasItem(containsString("Weekly rhythm: RUNNING on TUESDAY")));
    }

    @Test
    void substituteExceptionChangesRecommendedSportAndIdentifiesDeviation() {
        given()
                .header("Authorization", AUTHORIZATION)
                .contentType(ContentType.JSON)
                .body(Map.of("outcome", "SUBSTITUTE", "sport", "YOGA"))
                .when().put("/api/coach/exceptions/" + TODAY)
                .then()
                .statusCode(200);

        given()
                .header("Authorization", AUTHORIZATION)
                .when().post("/api/coach/trigger")
                .then()
                .statusCode(200)
                .body("primarySession.sport", equalTo("YOGA"))
                .body("primarySession.dose.doseType", equalTo("YOGA"))
                .body("optionalSessions", empty())
                .body("scheduleDeviation.outcome", equalTo("SUBSTITUTE"))
                .body("scheduleDeviation.exceptionDate", equalTo(TODAY))
                .body("scheduleDeviation.sourceSport", equalTo("RUNNING"))
                .body("scheduleDeviation.effectiveSport", equalTo("YOGA"))
                .body("rationale", hasItem(containsString("Weekly rhythm: RUNNING on TUESDAY")))
                .body("rationale", hasItem(containsString("substituted YOGA")));
    }

    @Test
    void moveExceptionSkipsSourceDateAndDoesNotCreateFollowUpSessions() {
        given()
                .header("Authorization", AUTHORIZATION)
                .contentType(ContentType.JSON)
                .body(Map.of("outcome", "MOVE", "targetDate", REST_DAY))
                .when().put("/api/coach/exceptions/" + TODAY)
                .then()
                .statusCode(200)
                .body("outcome", equalTo("MOVE"))
                .body("targetDate", equalTo(REST_DAY));

        given()
                .header("Authorization", AUTHORIZATION)
                .when().post("/api/coach/trigger")
                .then()
                .statusCode(200)
                .body("date", equalTo(TODAY))
                .body("restDay", equalTo(false))
                .body("primarySession", nullValue())
                .body("omittedSession", nullValue())
                .body("optionalSessions", empty())
                .body("scheduleDeviation.outcome", equalTo("MOVE"))
                .body("scheduleDeviation.exceptionDate", equalTo(TODAY))
                .body("scheduleDeviation.targetDate", equalTo(REST_DAY))
                .body("scheduleDeviation.sourceSport", equalTo("RUNNING"))
                .body("scheduleDeviation.effectiveSport", nullValue())
                .body("summary", containsString("moved to " + REST_DAY))
                .body("rationale", hasItem(containsString("no catch-up session is planned")));

        JsonScheduleExceptionStore restartedStore =
                new JsonScheduleExceptionStore(dataDirectory);
        assertEquals(Optional.of(ScheduleExceptionEntry.move(
                        LocalDate.parse(TODAY), LocalDate.parse(REST_DAY))),
                restartedStore.find(LocalDate.parse(TODAY)));
        assertTrue(restartedStore.find(LocalDate.parse(REST_DAY)).isEmpty());
    }

    @Test
    void moveOntoConfiguredTrainingWeekdayIsRejectedAsContradictory() {
        given()
                .header("Authorization", AUTHORIZATION)
                .contentType(ContentType.JSON)
                .body(Map.of("outcome", "MOVE", "targetDate", TOMORROW))
                .when().put("/api/coach/exceptions/" + TODAY)
                .then()
                .statusCode(409)
                .body("code", equalTo("CONTRADICTORY_SCHEDULE_EXCEPTION"))
                .body("correlationId", not(emptyOrNullString()))
                .body("message", nullValue());

        given()
                .header("Authorization", AUTHORIZATION)
                .when().get("/api/coach/exceptions")
                .then()
                .statusCode(200)
                .body("$", hasSize(0));
    }

    @Test
    void invalidDatesUnknownSportsAndMalformedRequestsReturnSanitisedErrors() {
        String invalidDateBody = given()
                .header("Authorization", AUTHORIZATION)
                .contentType(ContentType.JSON)
                .body(Map.of("outcome", "SKIP"))
                .when().put("/api/coach/exceptions/not-a-date")
                .then()
                .statusCode(400)
                .body("code", equalTo("INVALID_DATE"))
                .body("correlationId", not(emptyOrNullString()))
                .body("message", nullValue())
                .extract().asString();
        assertFalse(invalidDateBody.contains("not-a-date"));

        given()
                .header("Authorization", AUTHORIZATION)
                .contentType(ContentType.JSON)
                .body(Map.of("outcome", "MOVE", "targetDate", "2026-13-40"))
                .when().put("/api/coach/exceptions/" + TODAY)
                .then()
                .statusCode(400)
                .body("code", equalTo("INVALID_DATE"))
                .body("correlationId", not(emptyOrNullString()));

        String unknownSportBody = given()
                .header("Authorization", AUTHORIZATION)
                .contentType(ContentType.JSON)
                .body(Map.of("outcome", "SUBSTITUTE", "sport", "swimming"))
                .when().put("/api/coach/exceptions/" + TODAY)
                .then()
                .statusCode(400)
                .body("code", equalTo("UNKNOWN_SPORT"))
                .body("correlationId", not(emptyOrNullString()))
                .body("message", nullValue())
                .extract().asString();
        assertFalse(unknownSportBody.contains("swimming"));

        given()
                .header("Authorization", AUTHORIZATION)
                .contentType(ContentType.JSON)
                .body(Map.of("outcome", "EXPLODE"))
                .when().put("/api/coach/exceptions/" + TODAY)
                .then()
                .statusCode(400)
                .body("code", equalTo("INVALID_SCHEDULE_EXCEPTION"))
                .body("correlationId", not(emptyOrNullString()));

        given()
                .header("Authorization", AUTHORIZATION)
                .contentType(ContentType.JSON)
                .body(Map.of("outcome", "MOVE"))
                .when().put("/api/coach/exceptions/" + TODAY)
                .then()
                .statusCode(400)
                .body("code", equalTo("INVALID_SCHEDULE_EXCEPTION"));

        given()
                .header("Authorization", AUTHORIZATION)
                .contentType(ContentType.JSON)
                .body(Map.of("outcome", "SUBSTITUTE"))
                .when().put("/api/coach/exceptions/" + TODAY)
                .then()
                .statusCode(400)
                .body("code", equalTo("INVALID_SCHEDULE_EXCEPTION"));

        given()
                .header("Authorization", AUTHORIZATION)
                .contentType(ContentType.JSON)
                .body(Map.of("outcome", "SKIP", "sport", "YOGA"))
                .when().put("/api/coach/exceptions/" + TODAY)
                .then()
                .statusCode(400)
                .body("code", equalTo("INVALID_SCHEDULE_EXCEPTION"));

        given()
                .header("Authorization", AUTHORIZATION)
                .when().get("/api/coach/exceptions")
                .then()
                .statusCode(200)
                .body("$", hasSize(0));
    }

    @Test
    void contradictoryExceptionsReturnSanitisedConflictErrors() {
        given()
                .header("Authorization", AUTHORIZATION)
                .contentType(ContentType.JSON)
                .body(Map.of("outcome", "MOVE", "targetDate", TODAY))
                .when().put("/api/coach/exceptions/" + TODAY)
                .then()
                .statusCode(409)
                .body("code", equalTo("CONTRADICTORY_SCHEDULE_EXCEPTION"))
                .body("correlationId", not(emptyOrNullString()))
                .body("message", nullValue());

        given()
                .header("Authorization", AUTHORIZATION)
                .contentType(ContentType.JSON)
                .body(Map.of("outcome", "MOVE", "targetDate", REST_DAY))
                .when().put("/api/coach/exceptions/" + TODAY)
                .then()
                .statusCode(200);

        given()
                .header("Authorization", AUTHORIZATION)
                .contentType(ContentType.JSON)
                .body(Map.of("outcome", "MOVE", "targetDate", REST_DAY))
                .when().put("/api/coach/exceptions/" + DAY_AFTER)
                .then()
                .statusCode(409)
                .body("code", equalTo("CONTRADICTORY_SCHEDULE_EXCEPTION"))
                .body("correlationId", not(emptyOrNullString()));

        given()
                .header("Authorization", AUTHORIZATION)
                .contentType(ContentType.JSON)
                .body(Map.of("outcome", "SUBSTITUTE", "sport", "YOGA"))
                .when().put("/api/coach/exceptions/" + REST_DAY)
                .then()
                .statusCode(409)
                .body("code", equalTo("CONTRADICTORY_SCHEDULE_EXCEPTION"))
                .body("correlationId", not(emptyOrNullString()));

        given()
                .header("Authorization", AUTHORIZATION)
                .when().get("/api/coach/exceptions")
                .then()
                .statusCode(200)
                .body("$", hasSize(1))
                .body("[0].date", equalTo(TODAY));
    }

    public static class EnglishProfile implements QuarkusTestProfile {

        @Override
        public Map<String, String> getConfigOverrides() {
            return Map.of(
                    "coach.locale", "en",
                    "coach.weekly-rhythm.friday", "rest");
        }
    }

}
