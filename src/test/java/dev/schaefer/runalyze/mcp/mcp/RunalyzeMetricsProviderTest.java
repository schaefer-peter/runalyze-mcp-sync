package dev.schaefer.runalyze.mcp.mcp;

import dev.schaefer.runalyze.mcp.domain.ActivitySummary;
import dev.schaefer.runalyze.mcp.domain.HrvMetrics;
import dev.schaefer.runalyze.mcp.domain.SleepMetrics;
import dev.schaefer.runalyze.mcp.domain.TrainingLoadMetrics;
import dev.schaefer.runalyze.mcp.domain.TrainingMetrics;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RunalyzeMetricsProviderTest {

    private static final LocalDate DAY = LocalDate.of(2026, 12, 29);
    private static final ZoneId BERLIN = ZoneId.of("Europe/Berlin");
    private static final Clock FIXED_CLOCK = Clock.fixed(Instant.parse("2026-12-29T06:00:00Z"), BERLIN);

    @Test
    void mapsCompleteRunalyzeResponsesIntoDomainMetrics() {
        CapturingClient client = fixtureClient();
        RunalyzeMetricsProvider provider = new RunalyzeMetricsProvider(client, FIXED_CLOCK, BERLIN);

        TrainingMetrics metrics = provider.loadMetrics(DAY);

        assertEquals(DAY, metrics.date());
        SleepMetrics sleep = metrics.sleep();
        assertNotNull(sleep);
        assertEquals(DAY, sleep.date());
        assertEquals(7.4, sleep.durationHours(), 0.0001);
        assertEquals(78.0, sleep.qualityScore(), 0.0001);

        HrvMetrics hrv = metrics.hrv();
        assertNotNull(hrv);
        assertEquals(DAY, hrv.date());
        assertEquals(52.0, hrv.rmssdMs(), 0.0001);
        assertEquals(55.0, hrv.baselineMs(), 0.0001);

        TrainingLoadMetrics load = metrics.load();
        assertNotNull(load);
        assertEquals(DAY, load.date());
        assertEquals(62.0, load.ctl(), 0.0001);
        assertEquals(57.0, load.atl(), 0.0001);
        assertEquals(5.0, load.tsb(), 0.0001);
        assertEquals(1.05, load.acwr(), 0.0001);

        assertEquals(List.of(
                new ActivitySummary(1001L, DAY.minusDays(1), "Running", 43, 8.1, null)),
                metrics.recentActivities());

        assertEquals(Map.of("start_date", "2026-12-29", "end_date", "2026-12-29"),
                client.argumentsFor("get_sleep_summary"));
        assertEquals(Map.of("start_date", "2026-12-29", "end_date", "2026-12-29"),
                client.argumentsFor("get_hrv_trend"));
        assertEquals(Map.of(), client.argumentsFor("get_calculations"));
        assertEquals(
                Map.of("start_date", "2026-12-28", "end_date", "2026-12-29", "limit", 50),
                client.argumentsFor("get_activities"));
    }

    @Test
    void mapsMissingOptionalGroupsToNullWithoutInventingValues() {
        CapturingClient client = new CapturingClient(Map.of(
                "get_sleep_summary", "{\"items\":[]}",
                "get_hrv_trend", "{\"items\":[]}",
                "get_calculations", "{}",
                "get_activities", "{\"items\":[]}"));
        RunalyzeMetricsProvider provider = new RunalyzeMetricsProvider(client, FIXED_CLOCK, BERLIN);

        TrainingMetrics metrics = provider.loadMetrics(DAY);

        assertNull(metrics.sleep());
        assertNull(metrics.hrv());
        assertNull(metrics.load());
        assertTrue(metrics.recentActivities().isEmpty());
    }

    @Test
    void selectsNightlyRmssdAndConvertsUnitsWhenDefined() {
        CapturingClient client = new CapturingClient(Map.of(
                "get_sleep_summary", "{\"items\":[]}",
                "get_hrv_trend", "{\"items\":["
                        + "{\"date\":\"2026-12-29\",\"metric\":\"RMSSD\",\"measurement_type\":\"awake\","
                        + "\"hrv\":0.061,\"unit\":\"s\"},"
                        + "{\"date\":\"2026-12-29\",\"metric\":\"RMSSD\",\"measurement_type\":\"asleep\","
                        + "\"hrv\":0.052,\"unit\":\"s\"},"
                        + "{\"date\":\"2026-12-29\",\"metric\":\"SDNN\",\"measurement_type\":\"asleep\","
                        + "\"hrv\":71.0,\"unit\":\"ms\"}]}",
                "get_calculations", "{\"hrvBaseline\":55.0}",
                "get_activities", "{\"items\":[]}"));
        RunalyzeMetricsProvider provider = new RunalyzeMetricsProvider(client, FIXED_CLOCK, BERLIN);

        TrainingMetrics metrics = provider.loadMetrics(DAY);

        assertNotNull(metrics.hrv());
        assertEquals(52.0, metrics.hrv().rmssdMs(), 0.0001);
        assertEquals(55.0, metrics.hrv().baselineMs(), 0.0001);
    }

    @Test
    void keepsHrvBaselineWhenNoHrvMeasurementExists() {
        CapturingClient client = new CapturingClient(Map.of(
                "get_sleep_summary", "{\"items\":[]}",
                "get_hrv_trend", "{\"items\":[]}",
                "get_calculations", "{\"hrvBaseline\":54.5}",
                "get_activities", "{\"items\":[]}"));
        RunalyzeMetricsProvider provider = new RunalyzeMetricsProvider(client, FIXED_CLOCK, BERLIN);

        TrainingMetrics metrics = provider.loadMetrics(DAY);

        assertNotNull(metrics.hrv());
        assertNull(metrics.hrv().rmssdMs());
        assertEquals(54.5, metrics.hrv().baselineMs(), 0.0001);
    }

    @Test
    void filtersActivitiesToRollingTwentyFourHoursBeforeGeneration() {
        CapturingClient client = new CapturingClient(Map.of(
                "get_sleep_summary", "{\"items\":[]}",
                "get_hrv_trend", "{\"items\":[]}",
                "get_calculations", "{}",
                "get_activities", "{\"items\":["
                        + "{\"id\":1,\"sport\":\"Running\",\"date\":\"2026-12-28\","
                        + "\"datetime\":\"2026-12-28T06:59:59+01:00\",\"duration\":3000,\"distance\":10.0},"
                        + "{\"id\":2,\"sport\":\"Running\",\"date\":\"2026-12-28\","
                        + "\"datetime\":\"2026-12-28T07:00:00+01:00\",\"duration\":3600,\"distance\":12.0},"
                        + "{\"id\":3,\"sport\":\"Cycling\",\"date\":\"2026-12-29\","
                        + "\"datetime\":\"2026-12-29T05:30:00+01:00\",\"duration\":1800}]}"));
        RunalyzeMetricsProvider provider = new RunalyzeMetricsProvider(client, FIXED_CLOCK, BERLIN);

        TrainingMetrics metrics = provider.loadMetrics(DAY);

        assertEquals(List.of(
                new ActivitySummary(2L, DAY.minusDays(1), "Running", 60, 12.0, null),
                new ActivitySummary(3L, DAY, "Cycling", 30, null, null)),
                metrics.recentActivities());
    }

    @Test
    void rejectsSchemaViolationsInsteadOfReturningEmptyMetrics() {
        CapturingClient client = new CapturingClient(Map.of(
                "get_sleep_summary", "{\"items\":\"not-an-array\"}",
                "get_hrv_trend", "{\"items\":[]}",
                "get_calculations", "{}",
                "get_activities", "{\"items\":[]}"));
        RunalyzeMetricsProvider provider = new RunalyzeMetricsProvider(client, FIXED_CLOCK, BERLIN);

        McpClientException exception = assertThrows(
                McpClientException.class, () -> provider.loadMetrics(DAY));

        assertTrue(exception.getMessage().contains("invalid response"));
        assertFalse(exception.getMessage().contains("not-an-array"));
    }

    @Test
    void propagatesMcpClientErrorsInsteadOfReturningEmptyMetrics() {
        McpClient failingClient = (toolName, arguments) -> {
            throw new McpClientException("Runalyze MCP authentication failed");
        };
        RunalyzeMetricsProvider provider = new RunalyzeMetricsProvider(failingClient, FIXED_CLOCK, BERLIN);

        McpClientException exception = assertThrows(
                McpClientException.class, () -> provider.loadMetrics(DAY));

        assertEquals("Runalyze MCP authentication failed", exception.getMessage());
    }

    private CapturingClient fixtureClient() {
        Map<String, String> responses = new LinkedHashMap<>();
        responses.put("get_sleep_summary",
                FakeRunalyzeMcpServer.fixture("sleep-summary-response.json").toString());
        responses.put("get_hrv_trend",
                FakeRunalyzeMcpServer.fixture("hrv-trend-response.json").toString());
        responses.put("get_calculations",
                FakeRunalyzeMcpServer.fixture("calculations-response.json").toString());
        responses.put("get_activities",
                FakeRunalyzeMcpServer.fixture("activities-response.json").toString());
        return new CapturingClient(responses);
    }

    private static final class CapturingClient implements McpClient {

        private final Map<String, String> responses;
        private final Map<String, Map<String, Object>> calls = new LinkedHashMap<>();

        private CapturingClient(Map<String, String> responses) {
            this.responses = responses;
        }

        @Override
        public String callTool(String toolName, Map<String, Object> arguments) {
            calls.put(toolName, arguments == null ? Map.of() : Map.copyOf(arguments));
            String response = responses.get(toolName);
            if (response == null) {
                throw new McpClientException("Unexpected tool call: " + toolName);
            }
            return response;
        }

        private Map<String, Object> argumentsFor(String toolName) {
            return calls.get(toolName);
        }
    }
}
