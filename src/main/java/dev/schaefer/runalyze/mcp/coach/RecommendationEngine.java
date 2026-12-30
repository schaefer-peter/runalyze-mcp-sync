package dev.schaefer.runalyze.mcp.coach;

import dev.schaefer.runalyze.mcp.config.ReadinessConfig;
import dev.schaefer.runalyze.mcp.domain.ActivitySummary;
import dev.schaefer.runalyze.mcp.domain.HrvMetrics;
import dev.schaefer.runalyze.mcp.domain.Intensity;
import dev.schaefer.runalyze.mcp.domain.MetricGroup;
import dev.schaefer.runalyze.mcp.domain.ReadinessComponent;
import dev.schaefer.runalyze.mcp.domain.ReadinessComponentType;
import dev.schaefer.runalyze.mcp.domain.ReadinessLevel;
import dev.schaefer.runalyze.mcp.domain.ReadinessSource;
import dev.schaefer.runalyze.mcp.domain.SessionSuggestion;
import dev.schaefer.runalyze.mcp.domain.SleepMetrics;
import dev.schaefer.runalyze.mcp.domain.Sport;
import dev.schaefer.runalyze.mcp.domain.TrainingLoadMetrics;
import dev.schaefer.runalyze.mcp.domain.TrainingMetrics;
import dev.schaefer.runalyze.mcp.domain.TrainingRecommendation;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Derives a daily, cross-sport training recommendation from the available metrics.
 *
 * <p>The engine combines sleep, HRV and training load into a weighted readiness score and maps
 * the result to conservative or ambitious session suggestions. Available components are weighted
 * and renormalised over the components that are actually present.
 */
@ApplicationScoped
public class RecommendationEngine {

    private static final int NEUTRAL_SCORE = 50;
    private static final ReadinessConfig DEFAULT_CONFIG = ReadinessConfig.defaults();

    private final ReadinessConfig config;

    /**
     * Creates an engine with the provisional default readiness settings.
     */
    public RecommendationEngine() {
        this.config = DEFAULT_CONFIG;
    }

    /**
     * Creates an engine with the given validated readiness configuration.
     *
     * @param config readiness configuration, must not be {@code null}
     */
    @Inject
    public RecommendationEngine(ReadinessConfig config) {
        this.config = config;
    }

    /**
     * Generates a recommendation for the date stored in the metrics snapshot.
     *
     * @param metrics metrics snapshot, must not be {@code null}
     * @return daily training recommendation
     */
    public TrainingRecommendation recommend(TrainingMetrics metrics) {
        Objects.requireNonNull(metrics, "metrics must not be null");

        List<String> rationale = new ArrayList<>();
        List<ScoredComponent> scoredComponents = new ArrayList<>();

        SleepMetrics sleep = metrics.sleep();
        if (sleep != null && (sleep.durationHours() != null || sleep.qualityScore() != null)) {
            ComponentScore score = scoreSleep(sleep, rationale);
            scoredComponents.add(new ScoredComponent(
                    ReadinessComponentType.SLEEP, score.score(), config.sleepWeight(), score.assessment()));
        }

        HrvMetrics hrv = metrics.hrv();
        if (hrv != null && hrv.rmssdMs() != null && hrv.baselineMs() != null && hrv.baselineMs() > 0) {
            ComponentScore score = scoreHrv(hrv, rationale);
            scoredComponents.add(new ScoredComponent(
                    ReadinessComponentType.HRV, score.score(), config.hrvWeight(), score.assessment()));
        }

        TrainingLoadMetrics load = metrics.load();
        if (load != null && (load.effectiveTsb() != null || load.acwr() != null)) {
            ComponentScore score = scoreLoad(load, rationale);
            scoredComponents.add(new ScoredComponent(
                    ReadinessComponentType.TRAINING_LOAD, score.score(), config.loadWeight(), score.assessment()));
        }

        List<MetricGroup> missingMetrics = missingMetrics(metrics, scoredComponents);
        List<MetricGroup> missingRequired = config.requiredMetrics().stream()
                .filter(missingMetrics::contains)
                .toList();
        if (!missingRequired.isEmpty()) {
            throw new MissingRequiredMetricsException(missingRequired);
        }

        Double providedReadiness = metrics.runalyzeReadiness();
        if (providedReadiness != null && Double.isFinite(providedReadiness)) {
            return recommendFromRunalyze(
                    metrics, providedReadiness, missingMetrics);
        }

        double totalWeight = scoredComponents.stream()
                .mapToDouble(ScoredComponent::weight)
                .sum();
        boolean noMetricData = totalWeight == 0.0;
        double weightedScore = scoredComponents.stream()
                .mapToDouble(component -> component.score() * component.weight())
                .sum();
        double rawScore = noMetricData ? NEUTRAL_SCORE : weightedScore / totalWeight;
        rawScore -= recentActivityPenalty(metrics.recentActivities(), metrics.date(), rationale);

        int score = (int) Math.round(clamp(rawScore, 0.0, 100.0));
        ReadinessLevel readiness = classify(noMetricData, score);

        if (noMetricData) {
            rationale.add("No sleep, HRV or training load data available; using a conservative default plan.");
        } else if (!missingMetrics.isEmpty()) {
            rationale.add("Missing optional metric groups: " + missingLabels(missingMetrics) + ".");
        }

        List<ReadinessComponent> components = noMetricData
                ? List.of()
                : scoredComponents.stream()
                        .map(component -> new ReadinessComponent(
                                component.type(),
                                component.score(),
                                component.weight(),
                                component.weight() / totalWeight,
                                component.assessment()))
                        .toList();

        List<SessionSuggestion> sessions = switch (readiness) {
            case LOW -> recoverySessions();
            case MODERATE -> balancedSessions();
            case HIGH -> performanceSessions();
            case UNKNOWN -> conservativeSessions();
        };

        return new TrainingRecommendation(
                metrics.date(),
                readiness,
                score,
                ReadinessSource.APP_FORMULA,
                summaryFor(readiness),
                rationale,
                components,
                missingMetrics,
                sessions,
                Instant.now());
    }

    private TrainingRecommendation recommendFromRunalyze(
            TrainingMetrics metrics, double providedReadiness, List<MetricGroup> missingMetrics) {
        int score = (int) Math.round(clamp(providedReadiness, 0.0, 100.0));
        ReadinessLevel readiness = classify(false, score);
        List<String> rationale = new ArrayList<>();
        rationale.add(String.format(Locale.ROOT,
                "Readiness score %.0f provided by Runalyze.", providedReadiness));
        if (!missingMetrics.isEmpty()) {
            rationale.add("Missing optional metric groups: " + missingLabels(missingMetrics) + ".");
        }
        List<SessionSuggestion> sessions = switch (readiness) {
            case LOW -> recoverySessions();
            case MODERATE -> balancedSessions();
            case HIGH -> performanceSessions();
            case UNKNOWN -> conservativeSessions();
        };
        return new TrainingRecommendation(
                metrics.date(),
                readiness,
                score,
                ReadinessSource.RUNALYZE,
                summaryFor(readiness),
                rationale,
                List.of(),
                missingMetrics,
                sessions,
                Instant.now());
    }

    private List<MetricGroup> missingMetrics(
            TrainingMetrics metrics, List<ScoredComponent> scoredComponents) {
        List<MetricGroup> missing = new ArrayList<>();
        if (scoredComponents.stream().noneMatch(c -> c.type() == ReadinessComponentType.SLEEP)) {
            missing.add(MetricGroup.SLEEP);
        }
        if (scoredComponents.stream().noneMatch(c -> c.type() == ReadinessComponentType.HRV)) {
            missing.add(MetricGroup.HRV);
        }
        if (scoredComponents.stream().noneMatch(c -> c.type() == ReadinessComponentType.TRAINING_LOAD)) {
            missing.add(MetricGroup.TRAINING_LOAD);
        }
        if (metrics.recentActivities().isEmpty()) {
            missing.add(MetricGroup.ACTIVITIES);
        }
        return List.copyOf(missing);
    }

    private String missingLabels(List<MetricGroup> missing) {
        return missing.stream()
                .map(group -> switch (group) {
                    case SLEEP -> "sleep";
                    case HRV -> "hrv";
                    case TRAINING_LOAD -> "training load";
                    case ACTIVITIES -> "activities";
                })
                .reduce((left, right) -> left + ", " + right)
                .orElse("");
    }

    private ComponentScore scoreSleep(SleepMetrics sleep, List<String> rationale) {
        Double quality = sleep.qualityScore();
        Double duration = sleep.durationHours();

        double score;
        String assessment;
        if (quality != null && duration != null) {
            score = (clamp(quality, 0.0, 100.0) + durationScore(duration)) / 2.0;
            assessment = String.format(Locale.ROOT,
                    "Sleep: %.1f h with a quality score of %.0f/100.", duration, quality);
        } else if (quality != null) {
            score = clamp(quality, 0.0, 100.0);
            assessment = String.format(Locale.ROOT, "Sleep quality: %.0f/100 (duration unknown).", quality);
        } else {
            score = durationScore(duration);
            assessment = String.format(Locale.ROOT, "Sleep duration: %.1f h (quality unknown).", duration);
        }
        rationale.add(assessment);
        return new ComponentScore(score, assessment);
    }

    private double durationScore(double hours) {
        if (hours >= 8.0) {
            return 100.0;
        }
        if (hours >= 7.0) {
            return 85.0;
        }
        if (hours >= 6.0) {
            return 65.0;
        }
        if (hours >= 5.0) {
            return 40.0;
        }
        return 20.0;
    }

    private ComponentScore scoreHrv(HrvMetrics hrv, List<String> rationale) {
        double ratio = hrv.rmssdMs() / hrv.baselineMs();
        double score;
        String assessment;
        if (ratio >= 1.1) {
            score = 100.0;
            assessment = "clearly above baseline";
        } else if (ratio >= 1.0) {
            score = 90.0;
            assessment = "at or above baseline";
        } else if (ratio >= 0.95) {
            score = 75.0;
            assessment = "slightly below baseline";
        } else if (ratio >= 0.90) {
            score = 55.0;
            assessment = "below baseline";
        } else {
            score = 30.0;
            assessment = "clearly below baseline";
        }
        String text = String.format(Locale.ROOT,
                "HRV: rMSSD %.0f ms vs. baseline %.0f ms (ratio %.2f, %s).",
                hrv.rmssdMs(), hrv.baselineMs(), ratio, assessment);
        rationale.add(text);
        return new ComponentScore(score, text);
    }

    private ComponentScore scoreLoad(TrainingLoadMetrics load, List<String> rationale) {
        Double tsb = load.effectiveTsb();
        Double acwr = load.acwr();

        double sum = 0.0;
        int components = 0;
        List<String> assessments = new ArrayList<>();

        if (tsb != null) {
            sum += tsbScore(tsb);
            components++;
            String text = String.format(Locale.ROOT,
                    "Training stress balance (TSB): %+.1f (%s).", tsb, tsbAssessment(tsb));
            rationale.add(text);
            assessments.add(text);
        }
        if (acwr != null) {
            sum += acwrScore(acwr);
            components++;
            String text = String.format(Locale.ROOT,
                    "Acute:chronic workload ratio (ACWR): %.2f (%s).", acwr, acwrAssessment(acwr));
            rationale.add(text);
            assessments.add(text);
        }
        double score = components == 0 ? NEUTRAL_SCORE : sum / components;
        return new ComponentScore(score, String.join(" ", assessments));
    }

    private double tsbScore(double tsb) {
        if (tsb >= 5.0) {
            return 95.0;
        }
        if (tsb >= 0.0) {
            return 85.0;
        }
        if (tsb >= -10.0) {
            return 70.0;
        }
        if (tsb >= -20.0) {
            return 50.0;
        }
        return 25.0;
    }

    private String tsbAssessment(double tsb) {
        if (tsb >= 5.0) {
            return "fresh";
        }
        if (tsb >= 0.0) {
            return "balanced";
        }
        if (tsb >= -10.0) {
            return "moderately fatigued";
        }
        if (tsb >= -20.0) {
            return "fatigued";
        }
        return "heavily fatigued";
    }

    private double acwrScore(double acwr) {
        if (acwr < 0.8) {
            return 65.0;
        }
        if (acwr <= 1.3) {
            return 90.0;
        }
        if (acwr <= 1.5) {
            return 50.0;
        }
        return 25.0;
    }

    private String acwrAssessment(double acwr) {
        if (acwr < 0.8) {
            return "below optimal range";
        }
        if (acwr <= 1.3) {
            return "optimal range";
        }
        if (acwr <= 1.5) {
            return "elevated injury risk";
        }
        return "high injury risk";
    }

    private double recentActivityPenalty(
            List<ActivitySummary> activities, LocalDate date, List<String> rationale) {
        if (activities.isEmpty() || date == null) {
            return 0.0;
        }
        LocalDate windowStart = date.minusDays(1);
        boolean hardSession = activities.stream()
                .filter(activity -> activity.date() != null)
                .filter(activity -> !activity.date().isBefore(windowStart) && !activity.date().isAfter(date))
                .anyMatch(activity -> (activity.durationMinutes() != null
                                && activity.durationMinutes() >= config.hardSessionDurationMinutes())
                        || (activity.trainingLoad() != null
                                && activity.trainingLoad() >= config.hardSessionLoadThreshold()));
        if (hardSession) {
            rationale.add("High training stimulus within the last 24 hours; readiness score reduced.");
            return config.hardSessionPenalty();
        }
        return 0.0;
    }

    private ReadinessLevel classify(boolean noMetricData, int score) {
        if (noMetricData) {
            return ReadinessLevel.UNKNOWN;
        }
        if (score >= config.highThreshold()) {
            return ReadinessLevel.HIGH;
        }
        if (score >= config.moderateThreshold()) {
            return ReadinessLevel.MODERATE;
        }
        return ReadinessLevel.LOW;
    }

    private String summaryFor(ReadinessLevel readiness) {
        return switch (readiness) {
            case LOW -> "Recovery is the priority today: keep intensity low and focus on mobility and sleep.";
            case MODERATE -> "Solid readiness: combine an aerobic running session with moderate strength work.";
            case HIGH -> "High readiness: a good day for a quality running session and demanding strength work.";
            case UNKNOWN -> "Limited data available: start conservatively and adjust based on how you feel.";
        };
    }

    private List<SessionSuggestion> recoverySessions() {
        return List.of(
                new SessionSuggestion(Sport.YOGA, Intensity.RECOVERY,
                        "Restorative yoga and mobility",
                        "Gentle yoga flow, hip openers and breathing exercises to support recovery.",
                        25),
                new SessionSuggestion(Sport.RUNNING, Intensity.RECOVERY,
                        "Recovery walk or very easy jog",
                        "Keep the effort conversational (zone 1) or simply take a 25-minute walk.",
                        25),
                new SessionSuggestion(Sport.BODYWEIGHT, Intensity.RECOVERY,
                        "Gentle bodyweight mobility",
                        "Dynamic stretching, ankle and hip mobility, and relaxed core work.",
                        15));
    }

    private List<SessionSuggestion> balancedSessions() {
        return List.of(
                new SessionSuggestion(Sport.RUNNING, Intensity.EASY,
                        "Aerobic base run",
                        "Steady zone 2 run at a conversational pace.",
                        45),
                new SessionSuggestion(Sport.KETTLEBELL, Intensity.MODERATE,
                        "Kettlebell strength circuit",
                        "Swings, goblet squats, presses and carries at RPE 6-7.",
                        25),
                new SessionSuggestion(Sport.BODYWEIGHT, Intensity.EASY,
                        "Bodyweight core and mobility",
                        "Core stability, glute activation and a short mobility routine.",
                        15));
    }

    private List<SessionSuggestion> performanceSessions() {
        return List.of(
                new SessionSuggestion(Sport.RUNNING, Intensity.HARD,
                        "Quality run: tempo or intervals",
                        "Warm up for 15 minutes, then 3 x 8 minutes at threshold with 3-minute recoveries, "
                                + "followed by an easy cool-down.",
                        55),
                new SessionSuggestion(Sport.KETTLEBELL, Intensity.MODERATE,
                        "Heavy kettlebell strength",
                        "Swings, cleans, presses and squats at RPE 8 with long rests.",
                        30),
                new SessionSuggestion(Sport.YOGA, Intensity.RECOVERY,
                        "Yoga cool-down and mobility",
                        "Hip and hamstring focused flow to finish the day.",
                        15));
    }

    private List<SessionSuggestion> conservativeSessions() {
        return List.of(
                new SessionSuggestion(Sport.RUNNING, Intensity.EASY,
                        "Easy aerobic run",
                        "Comfortable zone 2 run at a conversational pace.",
                        35),
                new SessionSuggestion(Sport.KETTLEBELL, Intensity.EASY,
                        "Kettlebell technique session",
                        "Light swings, Turkish get-up progressions and carries with a focus on form.",
                        20),
                new SessionSuggestion(Sport.YOGA, Intensity.RECOVERY,
                        "Yoga and mobility",
                        "Gentle full-body mobility and breathing exercises.",
                        20));
    }

    private double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    private record ComponentScore(double score, String assessment) {
    }

    private record ScoredComponent(
            ReadinessComponentType type, double score, double weight, String assessment) {
    }
}
