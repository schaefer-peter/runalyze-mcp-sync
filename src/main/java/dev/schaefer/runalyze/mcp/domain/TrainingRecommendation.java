package dev.schaefer.runalyze.mcp.domain;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * Daily, cross-sport training recommendation derived from {@link TrainingMetrics}.
 *
 * <p>A recommendation contains at most one {@code primarySession}. Optional sessions are
 * modelled for future use but are never emitted automatically in v1. A rest day is an
 * explicit recommendation with readiness and rationale but no primary session.
 *
 * @param date             date the recommendation is valid for
 * @param readiness        readiness classification
 * @param readinessScore   readiness score between 0 and 100 (50 if no data is available)
 * @param readinessSource  source of the readiness score
 * @param restDay          whether the weekly rhythm configures a rest day
 * @param summary          short human-readable summary
 * @param rationale        factors that influenced the recommendation
 * @param components       individual component assessments of the app readiness formula
 * @param trends           availability and coverage of sleep and HRV trend components
 * @param missingMetrics   metric groups that were unavailable when the recommendation was generated
 * @param primarySession   primary session for the day, {@code null} on rest days or omitted sessions
 * @param omittedSession   transparency record when readiness omitted the configured session
 * @param scheduleDeviation applied schedule exception deviation, {@code null} when unaffected
 * @param optionalSessions optional sessions, always empty in v1
 * @param generatedAt      generation timestamp
 * @param activeHealthIssues health disease/injury entries active on the recommendation date, never {@code null}
 */
public record TrainingRecommendation(
        LocalDate date,
        ReadinessLevel readiness,
        int readinessScore,
        ReadinessSource readinessSource,
        boolean restDay,
        String summary,
        List<String> rationale,
        List<ReadinessComponent> components,
        List<TrendAssessment> trends,
        List<MetricGroup> missingMetrics,
        SessionSuggestion primarySession,
        SessionOmission omittedSession,
        ScheduleDeviation scheduleDeviation,
        List<SessionSuggestion> optionalSessions,
        Instant generatedAt,
        List<HealthIssue> activeHealthIssues) {

    public TrainingRecommendation {
        rationale = rationale == null ? List.of() : List.copyOf(rationale);
        components = components == null ? List.of() : List.copyOf(components);
        trends = trends == null ? List.of() : List.copyOf(trends);
        missingMetrics = missingMetrics == null ? List.of() : List.copyOf(missingMetrics);
        optionalSessions = optionalSessions == null ? List.of() : List.copyOf(optionalSessions);
        activeHealthIssues = activeHealthIssues == null ? List.of() : List.copyOf(activeHealthIssues);
        if (restDay && primarySession != null) {
            throw new IllegalArgumentException("Rest day recommendation must not contain a primary session");
        }
        if (restDay && omittedSession != null) {
            throw new IllegalArgumentException("Rest day recommendation must not contain an omitted session");
        }
        if (primarySession != null && omittedSession != null) {
            throw new IllegalArgumentException(
                    "Recommendation must not contain both a primary session and an omitted session");
        }
    }

    /**
     * Returns a copy of this recommendation with a new generation timestamp.
     *
     * @param generatedAt generation timestamp, must not be {@code null}
     * @return recommendation preserving all fields including active health issues
     */
    public TrainingRecommendation withGeneratedAt(Instant generatedAt) {
        return new TrainingRecommendation(
                date,
                readiness,
                readinessScore,
                readinessSource,
                restDay,
                summary,
                rationale,
                components,
                trends,
                missingMetrics,
                primarySession,
                omittedSession,
                scheduleDeviation,
                optionalSessions,
                generatedAt,
                activeHealthIssues);
    }

    /**
     * Creates a recommendation without active health issues.
     */
    public TrainingRecommendation(
            LocalDate date,
            ReadinessLevel readiness,
            int readinessScore,
            ReadinessSource readinessSource,
            boolean restDay,
            String summary,
            List<String> rationale,
            List<ReadinessComponent> components,
            List<TrendAssessment> trends,
            List<MetricGroup> missingMetrics,
            SessionSuggestion primarySession,
            SessionOmission omittedSession,
            ScheduleDeviation scheduleDeviation,
            List<SessionSuggestion> optionalSessions,
            Instant generatedAt) {
        this(date, readiness, readinessScore, readinessSource, restDay, summary, rationale, components,
                trends, missingMetrics, primarySession, omittedSession, scheduleDeviation, optionalSessions,
                generatedAt, List.of());
    }
}
