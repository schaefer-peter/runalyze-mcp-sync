package dev.schaefer.runalyze.mcp.config;

import java.util.Locale;

/**
 * Discrete action applied to the configured session when readiness is low.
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
        if (rawValue == null) {
            throw new IllegalArgumentException("low-readiness action must not be null");
        }
        String normalized = rawValue.trim().toUpperCase(Locale.ROOT);
        try {
            return LowReadinessAction.valueOf(normalized);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException(
                    "Unknown low-readiness dose action '" + rawValue + "' (expected reduce or omit)", e);
        }
    }
}
