package dev.schaefer.runalyze.mcp.domain;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * Daily, cross-sport training recommendation derived from {@link TrainingMetrics}.
 *
 * @param date           date the recommendation is valid for
 * @param readiness      readiness classification
 * @param readinessScore readiness score between 0 and 100 (50 if no data is available)
 * @param summary        short human-readable summary
 * @param rationale      factors that influenced the recommendation
 * @param sessions       suggested sessions across sports
 * @param generatedAt    generation timestamp
 */
public record TrainingRecommendation(
        LocalDate date,
        ReadinessLevel readiness,
        int readinessScore,
        String summary,
        List<String> rationale,
        List<SessionSuggestion> sessions,
        Instant generatedAt) {

    public TrainingRecommendation {
        rationale = rationale == null ? List.of() : List.copyOf(rationale);
        sessions = sessions == null ? List.of() : List.copyOf(sessions);
    }
}
