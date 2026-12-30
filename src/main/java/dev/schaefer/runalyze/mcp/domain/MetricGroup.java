package dev.schaefer.runalyze.mcp.domain;

import java.util.ArrayList;
import java.util.List;

/**
 * Metric groups provided by the Runalyze integration.
 */
public enum MetricGroup {
    SLEEP,
    HRV,
    TRAINING_LOAD,
    ACTIVITIES;

    /**
     * Parses a comma-separated list of configured metric group names.
     *
     * <p>Names are case-insensitive and accept hyphens or underscores as word separators.
     * An empty or blank value yields an empty list.
     *
     * @param rawConfig configured metric group list
     * @return parsed metric groups in configuration order
     * @throws IllegalArgumentException if a name is unknown
     */
    public static List<MetricGroup> parseList(String rawConfig) {
        if (rawConfig == null || rawConfig.isBlank()) {
            return List.of();
        }
        List<MetricGroup> groups = new ArrayList<>();
        for (String part : rawConfig.split(",")) {
            String trimmed = part.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            groups.add(parse(trimmed));
        }
        return List.copyOf(groups);
    }

    /**
     * Parses a single metric group name.
     *
     * @param name configured metric group name
     * @return matching metric group
     * @throws IllegalArgumentException if the name is unknown
     */
    public static MetricGroup parse(String name) {
        return EnumParsing.parse(MetricGroup.class, name, "metric group");
    }
}
