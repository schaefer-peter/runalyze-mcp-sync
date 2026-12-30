package dev.schaefer.runalyze.mcp.domain;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * Daily, cross-sport training recommendation derived from {@link TrainingMetrics}.
 *
 * @param date            date the recommendation is valid for
 * @param readiness       readiness classification
 * @param readinessScore  readiness score between 0 and 100 (50 if no data is available)
 * @param readinessSource source of the readiness score
 * @param summary         short human-readable summary
 * @param rationale       factors that influenced the recommendation
 * @param components      individual component assessments of the app readiness formula
 * @param trends          availability and coverage of sleep and HRV trend components
 * @param missingMetrics  metric groups that were unavailable when the recommendation was generated
 * @param sessions        suggested sessions across sports
 * @param generatedAt     generation timestamp
 */
public record TrainingRecommendation(
        LocalDate date,
        ReadinessLevel readiness,
        int readinessScore,
        ReadinessSource readinessSource,
        String summary,
        List<String> rationale,
        List<ReadinessComponent> components,
        List<TrendAssessment> trends,
        List<MetricGroup> missingMetrics,
        List<SessionSuggestion> sessions,
        Instant generatedAt) {

    public TrainingRecommendation {
        rationale = rationale == null ? List.of() : List.copyOf(rationale);
        components = components == null ? List.of() : List.copyOf(components);
        trends = trends == null ? List.of() : List.copyOf(trends);
        missingMetrics = missingMetrics == null ? List.of() : List.copyOf(missingMetrics);
        sessions = sessions == null ? List.of() : List.copyOf(sessions);
    }
}
