package dev.schaefer.runalyze.mcp.mcp;

import dev.schaefer.runalyze.mcp.domain.ActivitySummary;
import dev.schaefer.runalyze.mcp.domain.HealthIssue;
import dev.schaefer.runalyze.mcp.domain.HrvHistory;
import dev.schaefer.runalyze.mcp.domain.HrvMetrics;
import dev.schaefer.runalyze.mcp.domain.SleepHistory;
import dev.schaefer.runalyze.mcp.domain.SleepMetrics;
import dev.schaefer.runalyze.mcp.domain.TrainingLoadMetrics;
import dev.schaefer.runalyze.mcp.domain.TrainingMetrics;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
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
        assertNull(metrics.runalyzeReadiness());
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

        assertNotNull(metrics.sleepHistory());
        assertEquals(DAY.minusDays(7), metrics.sleepHistory().windowStart());
        assertEquals(DAY.minusDays(1), metrics.sleepHistory().windowEnd());
        assertEquals(5, metrics.sleepHistory().nights().size());
        assertTrue(metrics.sleepHistory().nights().stream()
                .noneMatch(night -> night.date().equals(DAY)));
        assertNotNull(metrics.hrvHistory());
        assertEquals(55.0, metrics.hrvHistory().baselineMs(), 0.0001);
        assertEquals(6, metrics.hrvHistory().measurements().size());
        assertTrue(metrics.hrvHistory().measurements().stream()
                .noneMatch(item -> item.date().equals(DAY)));

        assertEquals(List.of(
                Map.of("start_date", "2026-12-29", "end_date", "2026-12-29"),
                Map.of("start_date", "2026-12-22", "end_date", "2026-12-28")),
                client.argumentsForAll("get_sleep_summary"));
        assertEquals(List.of(
                Map.of("start_date", "2026-12-29", "end_date", "2026-12-29"),
                Map.of("start_date", "2026-12-22", "end_date", "2026-12-28")),
                client.argumentsForAll("get_hrv_trend"));
        assertEquals(Map.of(), client.argumentsFor("get_calculations"));
        assertEquals(
                Map.of("start_date", "2026-12-28", "end_date", "2026-12-29", "limit", 50),
                client.argumentsFor("get_activities"));
        assertEquals(Map.of("end_date", "2026-12-29", "limit", 200),
                client.argumentsFor("get_health_diseases"));
        assertEquals(List.of(new HealthIssue(
                42L,
                "illness",
                "Krankheit",
                "Erkältung",
                "Ganzkörper",
                "Grippe",
                LocalDate.of(2026, 12, 20),
                null,
                true)),
                metrics.activeHealthIssues());
    }

    @Test
    void keepsOnlyHealthIssuesOverlappingTheTargetDate() {
        CapturingClient client = new CapturingClient(Map.of(
                "get_sleep_summary", "{\"items\":[]}",
                "get_hrv_trend", "{\"items\":[]}",
                "get_calculations", "{}",
                "get_activities", "{\"items\":[]}",
                "get_health_diseases", "{\"items\":["
                        + healthItem(1, "2026-12-20", null, true, "Aktive Krankheit") + ","
                        + healthItem(2, "2026-12-29", "2026-12-29", true, "Heute") + ","
                        + healthItem(3, "2026-12-01", "2026-12-28", false, "Vorbei") + ","
                        + healthItem(4, "2026-12-30", null, false, "Zukunft") + ","
                        + healthItem(5, "2026-12-19", null, false, "Offen trotz is_current=false") + "]}"));
        RunalyzeMetricsProvider provider = new RunalyzeMetricsProvider(client, FIXED_CLOCK, BERLIN);

        TrainingMetrics metrics = provider.loadMetrics(DAY);

        assertEquals(List.of(1L, 2L, 5L),
                metrics.activeHealthIssues().stream().map(HealthIssue::id).toList());
    }

    @Test
    void ignoresMalformedHistoricalHealthEntriesOutsideTheTargetDate() {
        CapturingClient client = new CapturingClient(Map.of(
                "get_sleep_summary", "{\"items\":[]}",
                "get_hrv_trend", "{\"items\":[]}",
                "get_calculations", "{}",
                "get_activities", "{\"items\":[]}",
                "get_health_diseases", "{\"items\":["
                        + "{\"start_date\":\"2026-12-01\",\"end_date\":\"2026-12-10\","
                        + "\"id\":\"not-an-integer\",\"title\":\"\"},"
                        + healthItem(1, "2026-12-20", null, true, "Aktive Krankheit") + "]}"));
        RunalyzeMetricsProvider provider = new RunalyzeMetricsProvider(client, FIXED_CLOCK, BERLIN);

        TrainingMetrics metrics = provider.loadMetrics(DAY);

        assertEquals(List.of(1L),
                metrics.activeHealthIssues().stream().map(HealthIssue::id).toList());
    }

    @Test
    void loadsSevenCompletedDaysBeforeTodayAndExcludesTodayFromHistory() {
        CapturingClient client = new CapturingClient(Map.of(
                "get_sleep_summary", "{\"items\":["
                        + sleepItem("2026-12-21", 600, 90, false) + ","
                        + sleepItem("2026-12-22", 420, 80, false) + ","
                        + sleepItem("2026-12-24", 480, 90, false) + ","
                        + sleepItem("2026-12-28", 390, 70, false) + ","
                        + sleepItem("2026-12-28", 120, 60, true) + ","
                        + sleepItem("2026-12-29", 444, 78, false) + "]}",
                "get_hrv_trend", "{\"items\":["
                        + hrvItem("2026-12-21", 70.0) + ","
                        + hrvItem("2026-12-22", 56.0) + ","
                        + hrvItem("2026-12-23", 58.0) + ","
                        + hrvItem("2026-12-29", 52.0) + "]}",
                "get_calculations", "{\"hrvBaseline\":55.0}",
                "get_activities", "{\"items\":[]}"));
        RunalyzeMetricsProvider provider = new RunalyzeMetricsProvider(client, FIXED_CLOCK, BERLIN);

        TrainingMetrics metrics = provider.loadMetrics(DAY);

        SleepHistory sleepHistory = metrics.sleepHistory();
        assertNotNull(sleepHistory);
        assertEquals(DAY.minusDays(7), sleepHistory.windowStart());
        assertEquals(DAY.minusDays(1), sleepHistory.windowEnd());
        assertEquals(List.of(
                new SleepMetrics(DAY.minusDays(7), 7.0, 80.0),
                new SleepMetrics(DAY.minusDays(5), 8.0, 90.0),
                new SleepMetrics(DAY.minusDays(1), 6.5, 70.0)),
                sleepHistory.nights());
        assertTrue(sleepHistory.nights().stream().noneMatch(night -> night.date().equals(DAY)));

        HrvHistory hrvHistory = metrics.hrvHistory();
        assertNotNull(hrvHistory);
        assertEquals(DAY.minusDays(7), hrvHistory.windowStart());
        assertEquals(DAY.minusDays(1), hrvHistory.windowEnd());
        assertEquals(55.0, hrvHistory.baselineMs(), 0.0001);
        assertEquals(List.of(
                new HrvMetrics(DAY.minusDays(7), 56.0, null),
                new HrvMetrics(DAY.minusDays(6), 58.0, null)),
                hrvHistory.measurements());
        assertTrue(hrvHistory.measurements().stream().noneMatch(item -> item.date().equals(DAY)));

        assertEquals(List.of(
                Map.of("start_date", "2026-12-29", "end_date", "2026-12-29"),
                Map.of("start_date", "2026-12-22", "end_date", "2026-12-28")),
                client.argumentsForAll("get_sleep_summary"));
        assertEquals(List.of(
                Map.of("start_date", "2026-12-29", "end_date", "2026-12-29"),
                Map.of("start_date", "2026-12-22", "end_date", "2026-12-28")),
                client.argumentsForAll("get_hrv_trend"));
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
        assertNull(metrics.runalyzeReadiness());
        assertTrue(metrics.recentActivities().isEmpty());
    }

    @Test
    void prefersNightlyRmssdOverAwakeOrUnspecifiedMeasurements() {
        CapturingClient client = new CapturingClient(Map.of(
                "get_sleep_summary", "{\"items\":[]}",
                "get_hrv_trend", "{\"items\":["
                        + "{\"date\":\"2026-12-29\",\"metric\":\"RMSSD\",\"measurement_type\":\"awake\","
                        + "\"hrv\":60.0,\"unit\":\"ms\",\"datetime\":\"2026-12-29T03:00:00Z\"},"
                        + "{\"date\":\"2026-12-29\",\"metric\":\"RMSSD\",\"measurement_type\":\"overnight\","
                        + "\"hrv\":52.0,\"unit\":\"ms\",\"datetime\":\"2026-12-29T02:00:00Z\"},"
                        + "{\"date\":\"2026-12-29\",\"metric\":\"RMSSD\",\"measurement_type\":null,"
                        + "\"hrv\":65.0,\"unit\":\"ms\",\"datetime\":\"2026-12-29T04:00:00Z\"},"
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
    void rejectsUnsupportedHrvUnitsInsteadOfConvertingUnverifiedUnits() {
        Map<String, String> responses = validEmptyResponses();
        responses.put("get_hrv_trend", "{\"items\":["
                + "{\"date\":\"2026-12-29\",\"metric\":\"RMSSD\",\"measurement_type\":\"asleep\","
                + "\"hrv\":0.052,\"unit\":\"s\"}]}");

        assertInvalidResponse(responses);
    }

    @Test
    void choosesLongestNonNapSleepRecordForTheDay() {
        CapturingClient client = new CapturingClient(Map.of(
                "get_sleep_summary", "{\"items\":["
                        + "{\"date\":\"2026-12-29\",\"duration\":120,\"quality\":60,"
                        + "\"unit\":\"min\",\"is_nap\":false},"
                        + "{\"date\":\"2026-12-29\",\"duration\":444,\"quality\":78,"
                        + "\"unit\":\"min\",\"is_nap\":false},"
                        + "{\"date\":\"2026-12-29\",\"duration\":600,\"quality\":90,"
                        + "\"unit\":\"min\",\"is_nap\":true}]}",
                "get_hrv_trend", "{\"items\":[]}",
                "get_calculations", "{}",
                "get_activities", "{\"items\":[]}"));
        RunalyzeMetricsProvider provider = new RunalyzeMetricsProvider(client, FIXED_CLOCK, BERLIN);

        TrainingMetrics metrics = provider.loadMetrics(DAY);

        assertNotNull(metrics.sleep());
        assertEquals(7.4, metrics.sleep().durationHours(), 0.0001);
        assertEquals(78.0, metrics.sleep().qualityScore(), 0.0001);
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
    void usesRequestedDateForHistoricalActivityWindow() {
        CapturingClient client = new CapturingClient(Map.of(
                "get_sleep_summary", "{\"items\":[]}",
                "get_hrv_trend", "{\"items\":[]}",
                "get_calculations", "{}",
                "get_activities", "{\"items\":["
                        + "{\"id\":1,\"sport\":\"Running\",\"date\":\"2026-12-28\","
                        + "\"datetime\":\"2026-12-28T10:00:00+01:00\",\"duration\":1800},"
                        + "{\"id\":2,\"sport\":\"Running\",\"date\":\"2026-12-27\","
                        + "\"datetime\":\"2026-12-27T22:00:00+01:00\",\"duration\":1800}]}"));
        RunalyzeMetricsProvider provider = new RunalyzeMetricsProvider(client, FIXED_CLOCK, BERLIN);

        TrainingMetrics metrics = provider.loadMetrics(DAY.minusDays(1));

        assertEquals(List.of(new ActivitySummary(1L, DAY.minusDays(1), "Running", 30, null, null)),
                metrics.recentActivities());
    }

    @Test
    void includesDateOnlyActivitiesWithinLocalDateWindowWhenTimestampIsMissing() {
        CapturingClient client = new CapturingClient(Map.of(
                "get_sleep_summary", "{\"items\":[]}",
                "get_hrv_trend", "{\"items\":[]}",
                "get_calculations", "{}",
                "get_activities", "{\"items\":["
                        + "{\"id\":1,\"sport\":\"Running\",\"date\":\"2026-12-28\",\"duration\":1800},"
                        + "{\"id\":2,\"sport\":\"Running\",\"date\":\"2026-12-27\",\"duration\":1800},"
                        + "{\"id\":3,\"sport\":\"Running\",\"date\":\"2026-12-30\",\"duration\":1800}]}"));
        RunalyzeMetricsProvider provider = new RunalyzeMetricsProvider(client, FIXED_CLOCK, BERLIN);

        TrainingMetrics metrics = provider.loadMetrics(DAY);

        assertEquals(List.of(new ActivitySummary(1L, DAY.minusDays(1), "Running", 30, null, null)),
                metrics.recentActivities());
    }

    @Test
    void rejectsSchemaViolationsInsteadOfReturningEmptyMetrics() {
        Map<String, String> responses = validEmptyResponses();
        responses.put("get_sleep_summary", "{\"items\":\"not-an-array\"}");

        McpClientException exception = assertInvalidResponse(responses);

        assertFalse(exception.getMessage().contains("not-an-array"));
    }

    @Test
    void rejectsMalformedPayloadsAndMissingRequiredFields() {
        List<Map<String, String>> invalidCases = List.of(
                Map.of("get_sleep_summary", "not-json"),
                Map.of("get_sleep_summary", "[]"),
                Map.of("get_sleep_summary", ""),
                Map.of("get_sleep_summary", "{\"items\":[{\"date\":\"2026-12-29\","
                        + "\"duration\":444,\"quality\":78,\"is_nap\":false}]}"),
                Map.of("get_sleep_summary", "{\"items\":[{\"date\":\"2026-12-29\","
                        + "\"duration\":444,\"unit\":\"min\"}]}"),
                Map.of("get_sleep_summary", "{\"items\":[{\"date\":\"2026-12-29\","
                        + "\"quality\":78,\"unit\":\"min\",\"is_nap\":false}]}"),
                Map.of("get_sleep_summary", "{\"items\":[{\"date\":\"2026-12-29\","
                        + "\"duration\":444,\"unit\":\"hours\",\"is_nap\":false}]}"),
                Map.of("get_sleep_summary", "{\"items\":[{\"date\":\"not-a-date\","
                        + "\"duration\":444,\"unit\":\"min\",\"is_nap\":false}]}"),
                Map.of("get_hrv_trend", "{\"items\":[{\"date\":\"2026-12-29\","
                        + "\"metric\":\"RMSSD\",\"measurement_type\":\"asleep\",\"unit\":\"ms\"}]}"),
                Map.of("get_hrv_trend", "{\"items\":[{\"date\":\"2026-12-29\","
                        + "\"metric\":\"RMSSD\",\"measurement_type\":\"asleep\","
                        + "\"hrv\":52.0,\"unit\":\"ms\",\"datetime\":\"not-a-timestamp\"}]}"),
                Map.of("get_activities", "{\"items\":[{\"id\":1,\"sport\":\"Running\","
                        + "\"date\":\"2026-12-29\",\"datetime\":\"2026-12-29T05:00:00+01:00\"}]}"),
                Map.of("get_activities", "{\"items\":[{\"id\":1,\"sport\":\"Running\","
                        + "\"date\":\"2026-12-29\",\"datetime\":\"not-a-timestamp\","
                        + "\"duration\":1800}]}"),
                Map.of("get_health_diseases", "{\"items\":[{\"type\":\"illness\","
                        + "\"title\":\"Illness\"}]}"),
                Map.of("get_health_diseases", "{\"items\":[{\"type\":\"illness\","
                        + "\"title\":\"Illness\",\"start_date\":\"not-a-date\"}]}"),
                Map.of("get_health_diseases", "{\"items\":[{\"type\":\"illness\","
                        + "\"title\":\"Illness\",\"start_date\":\"2026-12-20\","
                        + "\"end_date\":\"not-a-date\"}]}"),
                Map.of("get_health_diseases", "{\"items\":[{\"id\":\"not-an-integer\","
                        + "\"type\":\"illness\",\"title\":\"Illness\","
                        + "\"start_date\":\"2026-12-20\"}]}"),
                Map.of("get_health_diseases", "{\"items\":[{\"type\":\"illness\","
                        + "\"title\":\"Illness\",\"start_date\":\"2026-12-20\","
                        + "\"is_current\":\"yes\"}]}"));
        for (Map<String, String> override : invalidCases) {
            Map<String, String> responses = validEmptyResponses();
            responses.putAll(override);
            assertInvalidResponse(responses);
        }
    }

    private McpClientException assertInvalidResponse(Map<String, String> responses) {
        RunalyzeMetricsProvider provider = new RunalyzeMetricsProvider(
                new CapturingClient(responses), FIXED_CLOCK, BERLIN);
        McpClientException exception = assertThrows(
                McpClientException.class, () -> provider.loadMetrics(DAY));
        assertTrue(exception.getMessage().contains("invalid response"));
        return exception;
    }

    private Map<String, String> validEmptyResponses() {
        Map<String, String> responses = new LinkedHashMap<>();
        responses.put("get_sleep_summary", "{\"items\":[]}");
        responses.put("get_hrv_trend", "{\"items\":[]}");
        responses.put("get_calculations", "{}");
        responses.put("get_activities", "{\"items\":[]}");
        return responses;
    }

    @Test
    void propagatesHealthToolErrorsInsteadOfContinuingWithoutHealthData() {
        McpClient client = (toolName, arguments) -> {
            if ("get_health_diseases".equals(toolName)) {
                throw new McpClientException("Runalyze MCP authentication failed");
            }
            return switch (toolName) {
                case "get_sleep_summary", "get_hrv_trend", "get_activities" -> "{\"items\":[]}";
                case "get_calculations" -> "{}";
                default -> throw new McpClientException("Unexpected tool call: " + toolName);
            };
        };
        RunalyzeMetricsProvider provider = new RunalyzeMetricsProvider(client, FIXED_CLOCK, BERLIN);

        McpClientException exception = assertThrows(
                McpClientException.class, () -> provider.loadMetrics(DAY));

        assertEquals("Runalyze MCP authentication failed", exception.getMessage());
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
        responses.put("get_health_diseases",
                FakeRunalyzeMcpServer.fixture("health-diseases-active-response.json").toString());
        return new CapturingClient(responses);
    }

    private String healthItem(
            long id, String startDate, String endDate, boolean current, String title) {
        return "{\"id\":" + id + ",\"type\":\"illness\",\"type_label\":\"Krankheit\","
                + "\"start_date\":\"" + startDate + "\","
                + "\"end_date\":" + (endDate == null ? "null" : "\"" + endDate + "\"") + ","
                + "\"is_current\":" + current + ",\"title\":\"" + title + "\"}";
    }

    private String sleepItem(String date, int duration, int quality, boolean nap) {
        return "{\"date\":\"" + date + "\",\"duration\":" + duration
                + ",\"quality\":" + quality + ",\"unit\":\"min\",\"is_nap\":" + nap + "}";
    }

    private String hrvItem(String date, double rmssd) {
        return "{\"date\":\"" + date + "\",\"metric\":\"RMSSD\",\"measurement_type\":\"asleep\","
                + "\"hrv\":" + rmssd + ",\"unit\":\"ms\"}";
    }

    private static final class CapturingClient implements McpClient {

        private final Map<String, String> responses;
        private final Map<String, List<Map<String, Object>>> calls = new LinkedHashMap<>();

        private CapturingClient(Map<String, String> responses) {
            this.responses = new LinkedHashMap<>(responses);
            this.responses.putIfAbsent("get_health_diseases", "{\"items\":[]}");
        }

        @Override
        public String callTool(String toolName, Map<String, Object> arguments) {
            calls.computeIfAbsent(toolName, ignored -> new ArrayList<>())
                    .add(arguments == null ? Map.of() : Map.copyOf(arguments));
            String response = responses.get(toolName);
            if (response == null) {
                throw new McpClientException("Unexpected tool call: " + toolName);
            }
            return response;
        }

        private Map<String, Object> argumentsFor(String toolName) {
            List<Map<String, Object>> recorded = calls.get(toolName);
            return recorded == null || recorded.isEmpty() ? null : recorded.get(0);
        }

        private List<Map<String, Object>> argumentsForAll(String toolName) {
            return List.copyOf(calls.getOrDefault(toolName, List.of()));
        }
    }
}
