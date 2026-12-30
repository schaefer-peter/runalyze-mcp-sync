package dev.schaefer.runalyze.mcp.coach;

import dev.schaefer.runalyze.mcp.domain.MetricGroup;

import java.util.List;
import java.util.stream.Collectors;

/**
 * Raised when a recommendation cannot be published because required metric groups are missing.
 */
public class MissingRequiredMetricsException extends RuntimeException {

    private final List<MetricGroup> missingMetrics;

    /**
     * Creates an exception listing the required metric groups that were unavailable.
     *
     * @param missingMetrics missing required metric groups
     */
    public MissingRequiredMetricsException(List<MetricGroup> missingMetrics) {
        super("Missing required metric groups: " + missingMetrics.stream()
                .map(Enum::name)
                .collect(Collectors.joining(", ")));
        this.missingMetrics = List.copyOf(missingMetrics);
    }

    /**
     * Returns the missing required metric groups.
     *
     * @return immutable list of missing required metric groups
     */
    public List<MetricGroup> missingMetrics() {
        return List.copyOf(missingMetrics);
    }
}
