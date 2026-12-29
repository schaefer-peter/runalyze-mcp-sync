package dev.schaefer.runalyze.mcp.mcp;

import dev.schaefer.runalyze.mcp.coach.MetricsProvider;
import dev.schaefer.runalyze.mcp.domain.ActivitySummary;
import dev.schaefer.runalyze.mcp.domain.HrvMetrics;
import dev.schaefer.runalyze.mcp.domain.SleepMetrics;
import dev.schaefer.runalyze.mcp.domain.TrainingLoadMetrics;
import dev.schaefer.runalyze.mcp.domain.TrainingMetrics;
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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Runalyze-backed implementation of {@link MetricsProvider}.
 *
 * <p>Calls the verified Runalyze MCP tools ({@code get_sleep_summary},
 * {@code get_hrv_trend}, {@code get_calculations} and {@code get_activities}) through
 * {@link McpClient} and maps their structured responses into the existing domain.
 * Missing optional groups become {@code null}; malformed responses and integration
 * failures raise {@link McpClientException}.
 */
@ApplicationScoped
public class RunalyzeMetricsProvider implements MetricsProvider {

    public static final String TOOL_GET_SLEEP_SUMMARY = "get_sleep_summary";
    public static final String TOOL_GET_HRV_TREND = "get_hrv_trend";
    public static final String TOOL_GET_CALCULATIONS = "get_calculations";
    public static final String TOOL_GET_ACTIVITIES = "get_activities";

    private static final int ACTIVITY_LIMIT = 50;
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

        JsonNode sleepRoot = callTool(TOOL_GET_SLEEP_SUMMARY, dateRangeArguments(date, date));
        JsonNode hrvRoot = callTool(TOOL_GET_HRV_TREND, dateRangeArguments(date, date));
        JsonNode calculationsRoot = callTool(TOOL_GET_CALCULATIONS, Map.of());
        JsonNode activitiesRoot = callTool(TOOL_GET_ACTIVITIES, activityArguments(date));

        SleepMetrics sleep = mapSleep(sleepRoot, date);
        HrvMetrics hrv = mapHrv(hrvRoot, calculationsRoot, date);
        TrainingLoadMetrics load = mapLoad(calculationsRoot, date);
        List<ActivitySummary> activities = mapActivities(activitiesRoot);

        return new TrainingMetrics(date, sleep, hrv, load, activities);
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
        for (JsonNode item : items) {
            requireObject(item, TOOL_GET_SLEEP_SUMMARY);
            if (optionalBoolean(item, "is_nap", TOOL_GET_SLEEP_SUMMARY)) {
                continue;
            }
            LocalDate date = itemDate(item, TOOL_GET_SLEEP_SUMMARY);
            if (!targetDate.equals(date)) {
                continue;
            }
            Double durationMinutes = optionalDouble(item, "duration", TOOL_GET_SLEEP_SUMMARY);
            Double durationHours = durationMinutes == null ? null : durationMinutes / 60.0;
            Double quality = optionalDouble(item, "quality", TOOL_GET_SLEEP_SUMMARY);
            return new SleepMetrics(targetDate, durationHours, quality);
        }
        return null;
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
        if ("asleep".equalsIgnoreCase(measurementType)) {
            return 0;
        }
        if ("awake".equalsIgnoreCase(measurementType)) {
            return 1;
        }
        return 2;
    }

    private Double toMilliseconds(double value, String unit, String toolName) {
        if (unit == null || unit.isBlank()
                || "ms".equalsIgnoreCase(unit)
                || "milliseconds".equalsIgnoreCase(unit)) {
            return value;
        }
        if ("s".equalsIgnoreCase(unit) || "seconds".equalsIgnoreCase(unit)) {
            return value * 1000.0;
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

    private List<ActivitySummary> mapActivities(JsonNode root) {
        JsonNode items = requireItems(root, TOOL_GET_ACTIVITIES);
        Instant now = clock.instant();
        Instant cutoff = now.minus(Duration.ofHours(ELAPSED_HOURS));
        LocalDate logicalDate = now.atZone(zoneId).toLocalDate();
        List<ActivitySummary> activities = new ArrayList<>();

        for (JsonNode item : items) {
            requireObject(item, TOOL_GET_ACTIVITIES);
            long id = requiredLong(item, "id", TOOL_GET_ACTIVITIES);
            String sport = optionalString(item, "sport", TOOL_GET_ACTIVITIES);
            Instant timestamp = optionalTimestamp(item, TOOL_GET_ACTIVITIES);
            LocalDate activityDate = timestamp == null
                    ? itemDate(item, TOOL_GET_ACTIVITIES)
                    : timestamp.atZone(zoneId).toLocalDate();
            if (timestamp != null) {
                if (timestamp.isBefore(cutoff) || timestamp.isAfter(now)) {
                    continue;
                }
            } else if (activityDate.isBefore(logicalDate.minusDays(1))
                    || activityDate.isAfter(logicalDate)) {
                continue;
            }
            Double seconds = optionalDouble(item, "duration", TOOL_GET_ACTIVITIES);
            Integer durationMinutes = seconds == null ? null : (int) Math.round(seconds / 60.0);
            Double distanceKm = optionalDouble(item, "distance", TOOL_GET_ACTIVITIES);
            activities.add(new ActivitySummary(
                    id, activityDate, sport, durationMinutes, distanceKm, null));
        }
        return List.copyOf(activities);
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
        try {
            return OffsetDateTime.parse(text).atZoneSameInstant(zoneId).toLocalDate();
        } catch (DateTimeParseException ignored) {
            // Try other verified ISO-8601 forms below.
        }
        try {
            return ZonedDateTime.parse(text).withZoneSameInstant(zoneId).toLocalDate();
        } catch (DateTimeParseException ignored) {
            // Try local date-time and instant below.
        }
        try {
            return LocalDateTime.parse(text).atZone(zoneId).toLocalDate();
        } catch (DateTimeParseException ignored) {
            // Try instant below.
        }
        try {
            return Instant.parse(text).atZone(zoneId).toLocalDate();
        } catch (DateTimeParseException e) {
            throw McpJson.invalidResponse(toolName);
        }
    }

    private Instant optionalTimestamp(JsonNode item, String toolName) {
        String dateTime = optionalString(item, DATE_TIME_FIELD, toolName);
        if (dateTime == null) {
            return null;
        }
        try {
            return OffsetDateTime.parse(dateTime).toInstant();
        } catch (DateTimeParseException ignored) {
            // Try zoned/local/instant forms below.
        }
        try {
            return ZonedDateTime.parse(dateTime).toInstant();
        } catch (DateTimeParseException ignored) {
            // Try local date-time and instant below.
        }
        try {
            return LocalDateTime.parse(dateTime).atZone(zoneId).toInstant();
        } catch (DateTimeParseException ignored) {
            // Try instant below.
        }
        try {
            return Instant.parse(dateTime);
        } catch (DateTimeParseException e) {
            throw McpJson.invalidResponse(toolName);
        }
    }

    private Instant itemTimestamp(JsonNode item) {
        String dateTime = optionalString(item, DATE_TIME_FIELD, TOOL_GET_HRV_TREND);
        if (dateTime == null) {
            return null;
        }
        try {
            return OffsetDateTime.parse(dateTime).toInstant();
        } catch (DateTimeParseException ignored) {
            return null;
        }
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
