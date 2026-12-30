package dev.schaefer.runalyze.mcp.config;

import dev.schaefer.runalyze.mcp.domain.EnumParsing;

/**
 * Discrete action applied to the configured session when readiness is low or unknown.
 */
public enum LowReadinessAction {
    REDUCE,
    OMIT;

    /**
     * Parses a configured low-readiness action.
     *
     * @param rawValue configured value
     * @return parsed action
     * @throws IllegalArgumentException if the value is not a known action
     */
    public static LowReadinessAction parse(String rawValue) {
        return EnumParsing.parse(
                LowReadinessAction.class, rawValue, "low-readiness dose action (expected reduce or omit)");
    }
}
