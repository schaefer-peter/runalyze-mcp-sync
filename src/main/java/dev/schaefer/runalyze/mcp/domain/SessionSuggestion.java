package dev.schaefer.runalyze.mcp.domain;

import java.util.List;
import java.util.Objects;

/**
 * A single structured training session suggestion for a specific sport.
 *
 * @param sport             recommended sport
 * @param title             short session title
 * @param description       actionable session description
 * @param dose              recommended dose after readiness-driven adjustments
 * @param baselineDose      unadjusted baseline dose before readiness-driven adjustments
 * @param adjustmentReasons structured reasons for readiness-driven dose adjustments
 */
public record SessionSuggestion(
        Sport sport,
        String title,
        String description,
        SessionDose dose,
        SessionDose baselineDose,
        List<AdjustmentReason> adjustmentReasons) {

    public SessionSuggestion {
        Objects.requireNonNull(sport, "sport must not be null");
        Objects.requireNonNull(title, "title must not be null");
        Objects.requireNonNull(description, "description must not be null");
        Objects.requireNonNull(dose, "dose must not be null");
        Objects.requireNonNull(baselineDose, "baselineDose must not be null");
        adjustmentReasons = adjustmentReasons == null ? List.of() : List.copyOf(adjustmentReasons);
    }
}
