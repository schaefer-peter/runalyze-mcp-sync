package dev.schaefer.runalyze.mcp.mcp;

import dev.schaefer.runalyze.mcp.coach.MetricsProvider;
import dev.schaefer.runalyze.mcp.domain.ActivitySummary;
import dev.schaefer.runalyze.mcp.domain.HealthIssue;
import dev.schaefer.runalyze.mcp.domain.HrvHistory;
import dev.schaefer.runalyze.mcp.domain.HrvMetrics;
import dev.schaefer.runalyze.mcp.domain.SleepHistory;
import dev.schaefer.runalyze.mcp.domain.SleepMetrics;
import dev.schaefer.runalyze.mcp.domain.TrainingLoadMetrics;
import dev.schaefer.runalyze.mcp.domain.TrainingMetrics;
import dev.schaefer.runalyze.mcp.domain.TrendWindow;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import tools.jackson.databind.JsonNode;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

/**
 * Runalyze-backed implementation of {@link MetricsProvider}.
 *
 * <p>Calls the verified Runalyze MCP tools ({@code get_sleep_summary},
 * {@code get_hrv_trend}, {@code get_calculations}, {@code get_activities} and
 * {@code get_health_diseases}) through {@link McpClient} and maps their structured
 * responses into the existing domain.
 * Missing optional groups become {@code null}; malformed responses and integration
 * failures raise {@link McpClientException}.
 *
 * <p>{@code get_calculations} is a current snapshot without a date argument, so
 * {@link #loadMetrics(LocalDate)} is intended for the current logical day. The date is
 * still used for date-scoped sleep/HRV/activity queries and activity window filtering.
 */
@ApplicationScoped
public class RunalyzeMetricsProvider implements MetricsProvider {

    public static final String TOOL_GET_SLEEP_SUMMARY = "get_sleep_summary";
    public static final String TOOL_GET_HRV_TREND = "get_hrv_trend";
    public static final String TOOL_GET_CALCULATIONS = "get_calculations";
    public static final String TOOL_GET_ACTIVITIES = "get_activities";
    public static final String TOOL_GET_HEALTH_DISEASES = "get_health_diseases";

    private static final int ACTIVITY_LIMIT = 50;
    private static final int HEALTH_ISSUE_LIMIT = 200;
    private static final int ELAPSED_HOURS = 24;
    private static final String ITEMS_FIELD = "items";
    private static final String DATE_FIELD = "date";
    private static final String DATE_TIME_FIELD = "datetime";

    private final McpClient mcpClient;
    private final Clock clock;
    private final ZoneId zoneId;

    @Inject
    public RunalyzeMetricsProvider(McpClient mcpClient, Clock clock, ZoneId zoneId) {
        this.mcpClient = mcpClient;
        this.clock = clock;
        this.zoneId = zoneId;
    }

    @Override
    public TrainingMetrics loadMetrics(LocalDate date) {
        Objects.requireNonNull(date, "date must not be null");

        LocalDate historyStart = TrendWindow.start(date);
        LocalDate historyEnd = TrendWindow.end(date);

        JsonNode sleepRoot = callTool(TOOL_GET_SLEEP_SUMMARY, dateRangeArguments(date, date));
        JsonNode hrvRoot = callTool(TOOL_GET_HRV_TREND, dateRangeArguments(date, date));
        JsonNode sleepHistoryRoot = callTool(
                TOOL_GET_SLEEP_SUMMARY, dateRangeArguments(historyStart, historyEnd));
        JsonNode hrvHistoryRoot = callTool(
                TOOL_GET_HRV_TREND, dateRangeArguments(historyStart, historyEnd));
        JsonNode calculationsRoot = callTool(TOOL_GET_CALCULATIONS, Map.of());
        JsonNode activitiesRoot = callTool(TOOL_GET_ACTIVITIES, activityArguments(date));
        // The default five-year lookback window ensures long-running entries are included;
        // filtering to entries overlapping the reference date happens locally.
        JsonNode healthDiseasesRoot = callTool(
                TOOL_GET_HEALTH_DISEASES,
                Map.of("end_date", date.toString(), "limit", HEALTH_ISSUE_LIMIT));

        SleepMetrics sleep = mapSleep(sleepRoot, date);
        HrvMetrics hrv = mapHrv(hrvRoot, calculationsRoot, date);
        SleepHistory sleepHistory = mapSleepHistory(sleepHistoryRoot, historyStart, historyEnd);
        HrvHistory hrvHistory = mapHrvHistory(
                hrvHistoryRoot, calculationsRoot, historyStart, historyEnd);
        TrainingLoadMetrics load = mapLoad(calculationsRoot, date);
        List<ActivitySummary> activities = mapActivities(activitiesRoot, date);
        List<HealthIssue> activeHealthIssues = mapActiveHealthIssues(healthDiseasesRoot, date);

        // The captured get_calculations schema exposes no readiness value, so no
        // Runalyze-provided readiness score is invented here.
        return new TrainingMetrics(
                date, sleep, hrv, load, activities, null, sleepHistory, hrvHistory,
                activeHealthIssues);
    }

    private JsonNode callTool(String toolName, Map<String, Object> arguments) {
        String result = mcpClient.callTool(toolName, arguments);
        return McpJson.readObject(result, toolName);
    }

    private Map<String, Object> dateRangeArguments(LocalDate start, LocalDate end) {
        return Map.of("start_date", start.toString(), "end_date", end.toString());
    }

    private Map<String, Object> activityArguments(LocalDate date) {
        Map<String, Object> arguments = new LinkedHashMap<>();
        arguments.put("start_date", date.minusDays(1).toString());
        arguments.put("end_date", date.toString());
        arguments.put("limit", ACTIVITY_LIMIT);
        return arguments;
    }

    private SleepMetrics mapSleep(JsonNode root, LocalDate targetDate) {
        JsonNode items = requireItems(root, TOOL_GET_SLEEP_SUMMARY);
        Double longestDuration = null;
        Double longestQuality = null;
        for (JsonNode item : items) {
            requireObject(item, TOOL_GET_SLEEP_SUMMARY);
            LocalDate date = itemDate(item, TOOL_GET_SLEEP_SUMMARY);
            if (!targetDate.equals(date)) {
                continue;
            }
            if (requiredBoolean(item, "is_nap", TOOL_GET_SLEEP_SUMMARY)) {
                continue;
            }
            Double durationMinutes = requiredDouble(item, "duration", TOOL_GET_SLEEP_SUMMARY);
            String unit = requiredString(item, "unit", TOOL_GET_SLEEP_SUMMARY);
            if (!"min".equalsIgnoreCase(unit)) {
                throw McpJson.invalidResponse(TOOL_GET_SLEEP_SUMMARY);
            }
            Double quality = optionalDouble(item, "quality", TOOL_GET_SLEEP_SUMMARY);
            if (longestDuration == null || durationMinutes > longestDuration) {
                longestDuration = durationMinutes;
                longestQuality = quality;
            }
        }
        return longestDuration == null
                ? null
                : new SleepMetrics(targetDate, longestDuration / 60.0, longestQuality);
    }

    private SleepHistory mapSleepHistory(
            JsonNode root, LocalDate windowStart, LocalDate windowEnd) {
        JsonNode items = requireItems(root, TOOL_GET_SLEEP_SUMMARY);
        Map<LocalDate, Double> longestDurationByDate = new TreeMap<>();
        Map<LocalDate, Double> qualityByDate = new LinkedHashMap<>();
        for (JsonNode item : items) {
            requireObject(item, TOOL_GET_SLEEP_SUMMARY);
            LocalDate date = itemDate(item, TOOL_GET_SLEEP_SUMMARY);
            if (date.isBefore(windowStart) || date.isAfter(windowEnd)) {
                continue;
            }
            if (requiredBoolean(item, "is_nap", TOOL_GET_SLEEP_SUMMARY)) {
                continue;
            }
            Double durationMinutes = requiredDouble(item, "duration", TOOL_GET_SLEEP_SUMMARY);
            String unit = requiredString(item, "unit", TOOL_GET_SLEEP_SUMMARY);
            if (!"min".equalsIgnoreCase(unit)) {
                throw McpJson.invalidResponse(TOOL_GET_SLEEP_SUMMARY);
            }
            Double quality = optionalDouble(item, "quality", TOOL_GET_SLEEP_SUMMARY);
            Double existing = longestDurationByDate.get(date);
            if (existing == null || durationMinutes > existing) {
                longestDurationByDate.put(date, durationMinutes);
                qualityByDate.put(date, quality);
            }
        }
        List<SleepMetrics> nights = new ArrayList<>();
        for (Map.Entry<LocalDate, Double> entry : longestDurationByDate.entrySet()) {
            nights.add(new SleepMetrics(
                    entry.getKey(), entry.getValue() / 60.0, qualityByDate.get(entry.getKey())));
        }
        nights.sort(Comparator.comparing(SleepMetrics::date));
        return new SleepHistory(windowStart, windowEnd, nights);
    }

    private HrvHistory mapHrvHistory(
            JsonNode hrvRoot,
            JsonNode calculationsRoot,
            LocalDate windowStart,
            LocalDate windowEnd) {
        JsonNode items = requireItems(hrvRoot, TOOL_GET_HRV_TREND);
        Map<LocalDate, HrvMeasurement> bestByDate = new TreeMap<>();
        for (JsonNode item : items) {
            requireObject(item, TOOL_GET_HRV_TREND);
            LocalDate date = itemDate(item, TOOL_GET_HRV_TREND);
            if (date.isBefore(windowStart) || date.isAfter(windowEnd)) {
                continue;
            }
            String metric = requiredString(item, "metric", TOOL_GET_HRV_TREND);
            if (!"rmssd".equalsIgnoreCase(metric)) {
                continue;
            }
            String measurementType = optionalString(item, "measurement_type", TOOL_GET_HRV_TREND);
            Double value = optionalDouble(item, "hrv", TOOL_GET_HRV_TREND);
            if (value == null) {
                throw McpJson.invalidResponse(TOOL_GET_HRV_TREND);
            }
            String unit = optionalString(item, "unit", TOOL_GET_HRV_TREND);
            Double rmssdMs = toMilliseconds(value, unit, TOOL_GET_HRV_TREND);
            HrvMeasurement candidate = new HrvMeasurement(
                    rmssdMs, measurementPriority(measurementType), itemTimestamp(item));
            HrvMeasurement current = bestByDate.get(date);
            if (current == null || candidate.isBetterThan(current)) {
                bestByDate.put(date, candidate);
            }
        }
        List<HrvMetrics> measurements = new ArrayList<>();
        for (Map.Entry<LocalDate, HrvMeasurement> entry : bestByDate.entrySet()) {
            measurements.add(new HrvMetrics(entry.getKey(), entry.getValue().rmssdMs(), null));
        }
        measurements.sort(Comparator.comparing(HrvMetrics::date));
        Double baseline = optionalDouble(calculationsRoot, "hrvBaseline", TOOL_GET_CALCULATIONS);
        return new HrvHistory(windowStart, windowEnd, baseline, measurements);
    }

    private HrvMetrics mapHrv(JsonNode hrvRoot, JsonNode calculationsRoot, LocalDate targetDate) {
        JsonNode items = requireItems(hrvRoot, TOOL_GET_HRV_TREND);
        HrvMeasurement best = null;
        for (JsonNode item : items) {
            requireObject(item, TOOL_GET_HRV_TREND);
            LocalDate date = itemDate(item, TOOL_GET_HRV_TREND);
            if (!targetDate.equals(date)) {
                continue;
            }
            String metric = requiredString(item, "metric", TOOL_GET_HRV_TREND);
            if (!"rmssd".equalsIgnoreCase(metric)) {
                continue;
            }
            String measurementType = optionalString(item, "measurement_type", TOOL_GET_HRV_TREND);
            Double value = optionalDouble(item, "hrv", TOOL_GET_HRV_TREND);
            if (value == null) {
                throw McpJson.invalidResponse(TOOL_GET_HRV_TREND);
            }
            String unit = optionalString(item, "unit", TOOL_GET_HRV_TREND);
            Double rmssdMs = toMilliseconds(value, unit, TOOL_GET_HRV_TREND);
            int priority = measurementPriority(measurementType);
            Instant timestamp = itemTimestamp(item);
            HrvMeasurement candidate = new HrvMeasurement(rmssdMs, priority, timestamp);
            if (best == null || candidate.isBetterThan(best)) {
                best = candidate;
            }
        }

        Double rmssd = best == null ? null : best.rmssdMs();
        Double baseline = optionalDouble(calculationsRoot, "hrvBaseline", TOOL_GET_CALCULATIONS);
        if (rmssd == null && baseline == null) {
            return null;
        }
        return new HrvMetrics(targetDate, rmssd, baseline);
    }

    private int measurementPriority(String measurementType) {
        if (measurementType == null) {
            return 2;
        }
        String normalized = measurementType.trim().toLowerCase(Locale.ROOT);
        if ("asleep".equals(normalized) || "overnight".equals(normalized)) {
            return 0;
        }
        if ("awake".equals(normalized)) {
            return 1;
        }
        return 2;
    }

    private Double toMilliseconds(double value, String unit, String toolName) {
        if (unit == null || "ms".equalsIgnoreCase(unit.trim())) {
            return value;
        }
        throw McpJson.invalidResponse(toolName);
    }

    private TrainingLoadMetrics mapLoad(JsonNode calculationsRoot, LocalDate date) {
        Double ctl = optionalDouble(calculationsRoot, "fitness", TOOL_GET_CALCULATIONS);
        Double atl = optionalDouble(calculationsRoot, "fatigue", TOOL_GET_CALCULATIONS);
        Double tsb = optionalDouble(calculationsRoot, "performance", TOOL_GET_CALCULATIONS);
        Double acwr = optionalDouble(
                calculationsRoot, "acuteChronicWorkloadRatio", TOOL_GET_CALCULATIONS);
        if (ctl == null && atl == null && tsb == null && acwr == null) {
            return null;
        }
        return new TrainingLoadMetrics(date, ctl, atl, tsb, acwr);
    }

    private List<ActivitySummary> mapActivities(JsonNode root, LocalDate targetDate) {
        JsonNode items = requireItems(root, TOOL_GET_ACTIVITIES);
        Instant now = clock.instant();
        LocalDate currentDate = now.atZone(zoneId).toLocalDate();
        Instant windowEnd = targetDate.equals(currentDate)
                ? now
                : targetDate.plusDays(1).atStartOfDay(zoneId).toInstant().minusNanos(1);
        Instant cutoff = windowEnd.minus(Duration.ofHours(ELAPSED_HOURS));
        List<ActivitySummary> activities = new ArrayList<>();

        for (JsonNode item : items) {
            requireObject(item, TOOL_GET_ACTIVITIES);
            Instant timestamp = optionalTimestamp(item, TOOL_GET_ACTIVITIES);
            LocalDate activityDate = timestamp == null
                    ? itemDate(item, TOOL_GET_ACTIVITIES)
                    : timestamp.atZone(zoneId).toLocalDate();
            if (timestamp != null) {
                if (timestamp.isBefore(cutoff) || timestamp.isAfter(windowEnd)) {
                    continue;
                }
            } else if (activityDate.isBefore(targetDate.minusDays(1))
                    || activityDate.isAfter(targetDate)) {
                // The verified get_activities schema may omit datetime. In that case the
                // rolling 24-hour window degrades to date precision: previous local day
                // and today, rather than claiming a precise 24-hour window.
                continue;
            }
            long id = requiredLong(item, "id", TOOL_GET_ACTIVITIES);
            String sport = optionalString(item, "sport", TOOL_GET_ACTIVITIES);
            Double seconds = requiredDouble(item, "duration", TOOL_GET_ACTIVITIES);
            Integer durationMinutes = (int) Math.round(seconds / 60.0);
            Double distanceKm = optionalDouble(item, "distance", TOOL_GET_ACTIVITIES);
            activities.add(new ActivitySummary(
                    id, activityDate, sport, durationMinutes, distanceKm, null));
        }
        return List.copyOf(activities);
    }

    private List<HealthIssue> mapActiveHealthIssues(JsonNode root, LocalDate targetDate) {
        JsonNode items = requireItems(root, TOOL_GET_HEALTH_DISEASES);
        List<HealthIssue> active = new ArrayList<>();
        for (JsonNode item : items) {
            requireObject(item, TOOL_GET_HEALTH_DISEASES);
            LocalDate startDate = requiredDate(item, "start_date", TOOL_GET_HEALTH_DISEASES);
            LocalDate endDate = optionalDate(item, "end_date", TOOL_GET_HEALTH_DISEASES);
            if (!HealthIssue.overlaps(startDate, endDate, targetDate)) {
                continue;
            }
            HealthIssue issue = new HealthIssue(
                    optionalLong(item, "id", TOOL_GET_HEALTH_DISEASES),
                    requiredString(item, "type", TOOL_GET_HEALTH_DISEASES),
                    optionalString(item, "type_label", TOOL_GET_HEALTH_DISEASES),
                    requiredString(item, "title", TOOL_GET_HEALTH_DISEASES),
                    optionalString(item, "body_party", TOOL_GET_HEALTH_DISEASES),
                    optionalString(item, "disease_label", TOOL_GET_HEALTH_DISEASES),
                    startDate,
                    endDate,
                    optionalBoolean(item, "is_current", TOOL_GET_HEALTH_DISEASES));
            active.add(issue);
        }
        return List.copyOf(active);
    }

    private LocalDate requiredDate(JsonNode parent, String field, String toolName) {
        return parseDate(requiredString(parent, field, toolName), toolName);
    }

    private LocalDate optionalDate(JsonNode parent, String field, String toolName) {
        String text = optionalString(parent, field, toolName);
        return text == null ? null : parseDate(text, toolName);
    }

    private LocalDate parseDate(String text, String toolName) {
        try {
            return LocalDate.parse(text);
        } catch (DateTimeParseException e) {
            throw McpJson.invalidResponse(toolName);
        }
    }

    private Long optionalLong(JsonNode parent, String field, String toolName) {
        JsonNode node = parent.get(field);
        if (node == null || node.isNull()) {
            return null;
        }
        if (!node.isIntegralNumber()) {
            throw McpJson.invalidResponse(toolName);
        }
        return node.asLong();
    }

    private boolean optionalBoolean(JsonNode parent, String field, String toolName) {
        JsonNode node = parent.get(field);
        if (node == null || node.isNull()) {
            return false;
        }
        if (!node.isBoolean()) {
            throw McpJson.invalidResponse(toolName);
        }
        return node.booleanValue();
    }

    private JsonNode requireItems(JsonNode root, String toolName) {
        JsonNode items = root.get(ITEMS_FIELD);
        if (items == null || !items.isArray()) {
            throw McpJson.invalidResponse(toolName);
        }
        return items;
    }

    private void requireObject(JsonNode node, String toolName) {
        if (node == null || !node.isObject()) {
            throw McpJson.invalidResponse(toolName);
        }
    }

    private LocalDate itemDate(JsonNode item, String toolName) {
        String date = optionalString(item, DATE_FIELD, toolName);
        if (date != null) {
            try {
                return LocalDate.parse(date);
            } catch (DateTimeParseException e) {
                return parseDateTimeAsDate(date, toolName);
            }
        }
        String dateTime = optionalString(item, DATE_TIME_FIELD, toolName);
        if (dateTime == null) {
            throw McpJson.invalidResponse(toolName);
        }
        return parseDateTimeAsDate(dateTime, toolName);
    }

    private LocalDate parseDateTimeAsDate(String text, String toolName) {
        return parseInstant(text, toolName).atZone(zoneId).toLocalDate();
    }

    private Instant parseInstant(String text, String toolName) {
        try {
            return OffsetDateTime.parse(text).toInstant();
        } catch (DateTimeParseException ignored) {
            // Try other verified ISO-8601 forms below.
        }
        try {
            return ZonedDateTime.parse(text).toInstant();
        } catch (DateTimeParseException ignored) {
            // Try local date-time and instant below.
        }
        try {
            return LocalDateTime.parse(text).atZone(zoneId).toInstant();
        } catch (DateTimeParseException ignored) {
            // Try instant below.
        }
        try {
            return Instant.parse(text);
        } catch (DateTimeParseException e) {
            throw McpJson.invalidResponse(toolName);
        }
    }

    private Instant optionalTimestamp(JsonNode item, String toolName) {
        String dateTime = optionalString(item, DATE_TIME_FIELD, toolName);
        if (dateTime == null) {
            return null;
        }
        return parseInstant(dateTime, toolName);
    }

    private Instant itemTimestamp(JsonNode item) {
        String dateTime = optionalString(item, DATE_TIME_FIELD, TOOL_GET_HRV_TREND);
        if (dateTime == null) {
            return null;
        }
        return parseInstant(dateTime, TOOL_GET_HRV_TREND);
    }

    private boolean requiredBoolean(JsonNode parent, String field, String toolName) {
        JsonNode node = parent.get(field);
        if (node == null || !node.isBoolean()) {
            throw McpJson.invalidResponse(toolName);
        }
        return node.booleanValue();
    }

    private Double optionalDouble(JsonNode parent, String field, String toolName) {
        JsonNode node = parent.get(field);
        if (node == null || node.isNull()) {
            return null;
        }
        if (!node.isNumber()) {
            throw McpJson.invalidResponse(toolName);
        }
        return node.doubleValue();
    }

    private Double requiredDouble(JsonNode parent, String field, String toolName) {
        Double value = optionalDouble(parent, field, toolName);
        if (value == null) {
            throw McpJson.invalidResponse(toolName);
        }
        return value;
    }

    private String optionalString(JsonNode parent, String field, String toolName) {
        JsonNode node = parent.get(field);
        if (node == null || node.isNull()) {
            return null;
        }
        if (!node.isString()) {
            throw McpJson.invalidResponse(toolName);
        }
        return node.asString();
    }

    private String requiredString(JsonNode parent, String field, String toolName) {
        String value = optionalString(parent, field, toolName);
        if (value == null || value.isBlank()) {
            throw McpJson.invalidResponse(toolName);
        }
        return value;
    }

    private long requiredLong(JsonNode parent, String field, String toolName) {
        JsonNode node = parent.get(field);
        if (node == null || !node.isIntegralNumber()) {
            throw McpJson.invalidResponse(toolName);
        }
        return node.asLong();
    }

    private record HrvMeasurement(Double rmssdMs, int priority, Instant timestamp) {

        boolean isBetterThan(HrvMeasurement other) {
            if (priority != other.priority) {
                return priority < other.priority;
            }
            if (timestamp == null) {
                return false;
            }
            return other.timestamp == null || timestamp.isAfter(other.timestamp);
        }
    }
}
