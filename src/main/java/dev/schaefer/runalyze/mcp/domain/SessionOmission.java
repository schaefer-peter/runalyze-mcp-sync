package dev.schaefer.runalyze.mcp.domain;

import java.util.List;
import java.util.Objects;

/**
 * Transparency record for a configured session that was omitted by readiness-driven adjustment.
 *
 * @param sport             configured sport that was omitted
 * @param baselineDose      unadjusted baseline dose of the omitted session
 * @param adjustmentReasons structured reasons for omitting the session
 */
public record SessionOmission(
        Sport sport,
        SessionDose baselineDose,
        List<AdjustmentReason> adjustmentReasons) {

    public SessionOmission {
        Objects.requireNonNull(sport, "sport must not be null");
        Objects.requireNonNull(baselineDose, "baselineDose must not be null");
        adjustmentReasons = adjustmentReasons == null ? List.of() : List.copyOf(adjustmentReasons);
    }
}
