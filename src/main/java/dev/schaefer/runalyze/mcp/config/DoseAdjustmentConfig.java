package dev.schaefer.runalyze.mcp.config;

import java.util.Objects;

/**
 * Validated configuration of readiness-driven dose adjustments.
 *
 * @param lowReadinessAction action applied to the configured session for low readiness
 */
public record DoseAdjustmentConfig(LowReadinessAction lowReadinessAction) {

    public DoseAdjustmentConfig {
        Objects.requireNonNull(lowReadinessAction, "lowReadinessAction must not be null");
    }

    /**
     * Returns the provisional default dose adjustment configuration.
     *
     * @return default dose adjustment configuration
     */
    public static DoseAdjustmentConfig defaults() {
        return new DoseAdjustmentConfig(LowReadinessAction.REDUCE);
    }
}
