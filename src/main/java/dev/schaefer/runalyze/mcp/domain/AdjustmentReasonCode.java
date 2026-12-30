package dev.schaefer.runalyze.mcp.domain;

/**
 * Stable machine-readable categories for readiness-driven session dose adjustments.
 */
public enum AdjustmentReasonCode {
    LOW_READINESS_REDUCED_DOSE,
    LOW_READINESS_OMITTED_SESSION,
    UNKNOWN_READINESS_CONSERVATIVE_DOSE,
    UNKNOWN_READINESS_OMITTED_SESSION
}
