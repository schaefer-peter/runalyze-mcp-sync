package dev.schaefer.runalyze.mcp.domain;

import java.util.Objects;

/**
 * Structured explanation of a readiness-driven dose adjustment.
 *
 * @param code        stable category of the adjustment
 * @param explanation human-readable explanation of the adjustment
 */
public record AdjustmentReason(AdjustmentReasonCode code, String explanation) {

    public AdjustmentReason {
        Objects.requireNonNull(code, "code must not be null");
        Objects.requireNonNull(explanation, "explanation must not be null");
        if (explanation.isBlank()) {
            throw new IllegalArgumentException("explanation must not be blank");
        }
    }
}
