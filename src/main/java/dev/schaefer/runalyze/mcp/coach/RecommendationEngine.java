package dev.schaefer.runalyze.mcp.coach;

import dev.schaefer.runalyze.mcp.config.DoseAdjustmentConfig;
import dev.schaefer.runalyze.mcp.config.LowReadinessAction;
import dev.schaefer.runalyze.mcp.config.ReadinessConfig;
import dev.schaefer.runalyze.mcp.config.RecommendationEngineSettings;
import dev.schaefer.runalyze.mcp.config.WeeklyRhythm;
import dev.schaefer.runalyze.mcp.domain.ActivitySummary;
import dev.schaefer.runalyze.mcp.domain.HealthIssue;
import dev.schaefer.runalyze.mcp.domain.HrvHistory;
import dev.schaefer.runalyze.mcp.domain.HrvMetrics;
import dev.schaefer.runalyze.mcp.domain.MetricGroup;
import dev.schaefer.runalyze.mcp.domain.ReadinessComponent;
import dev.schaefer.runalyze.mcp.domain.ReadinessComponentType;
import dev.schaefer.runalyze.mcp.domain.ReadinessLevel;
import dev.schaefer.runalyze.mcp.domain.ReadinessSource;
import dev.schaefer.runalyze.mcp.domain.ScheduleDeviation;
import dev.schaefer.runalyze.mcp.domain.ScheduleExceptionEntry;
import dev.schaefer.runalyze.mcp.domain.ScheduleExceptionOutcome;
import dev.schaefer.runalyze.mcp.domain.SessionOmission;
import dev.schaefer.runalyze.mcp.domain.SessionSuggestion;
import dev.schaefer.runalyze.mcp.domain.SleepHistory;
import dev.schaefer.runalyze.mcp.domain.SleepMetrics;
import dev.schaefer.runalyze.mcp.domain.Sport;
import dev.schaefer.runalyze.mcp.domain.TrainingLoadMetrics;
import dev.schaefer.runalyze.mcp.domain.TrainingMetrics;
import dev.schaefer.runalyze.mcp.domain.TrainingRecommendation;
import dev.schaefer.runalyze.mcp.domain.TrendAssessment;
import dev.schaefer.runalyze.mcp.domain.TrendWindow;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Derives a daily, cross-sport training recommendation from the available metrics.
 *
 * <p>The engine combines sleep, HRV and training load into a weighted readiness score and maps
 * the result to conservative or ambitious session suggestions. Available components are weighted
 * and renormalised over the components that are actually present.
 */
@ApplicationScoped
public class RecommendationEngine implements RecommendationGenerator {

    private static final int NEUTRAL_SCORE = 50;

    private final ReadinessConfig config;
    private final WeeklyRhythm weeklyRhythm;
    private final DoseAdjustmentConfig doseAdjustmentConfig;
    private final ScheduleExceptionResolver scheduleExceptionResolver;
    private final Clock clock;
    private final CoachMessages messages;

    /**
     * Creates an engine with the provisional default settings and default German language.
     */
    public RecommendationEngine() {
        this(RecommendationEngineSettings.defaults());
    }

    /**
     * Creates an engine with explicit validated collaborator settings.
     *
     * @param settings engine settings, must not be {@code null}
     */
    @Inject
    public RecommendationEngine(RecommendationEngineSettings settings) {
        this.config = settings.readinessConfig();
        this.weeklyRhythm = settings.weeklyRhythm();
        this.doseAdjustmentConfig = settings.doseAdjustmentConfig();
        this.messages = new CoachMessages(settings.language());
        this.scheduleExceptionResolver = new ScheduleExceptionResolver(this.weeklyRhythm, this.messages);
        this.clock = settings.clock();
    }

    /**
     * Generates a recommendation for the date stored in the metrics snapshot.
     *
     * @param metrics metrics snapshot, must not be {@code null}
     * @return daily training recommendation
     */
    @Override
    public TrainingRecommendation recommend(TrainingMetrics metrics) {
        return recommend(metrics, List.of());
    }

    /**
     * Generates a recommendation taking stored date-specific schedule exceptions into account.
     *
     * @param metrics            metrics snapshot, must not be {@code null}
     * @param scheduleExceptions stored schedule exceptions, must not be {@code null}
     * @return daily training recommendation
     */
    @Override
    public TrainingRecommendation recommend(
            TrainingMetrics metrics, List<ScheduleExceptionEntry> scheduleExceptions) {
        Objects.requireNonNull(metrics, "metrics must not be null");
        Objects.requireNonNull(scheduleExceptions, "scheduleExceptions must not be null");
        LocalDate date = Objects.requireNonNull(metrics.date(), "metrics.date must not be null");

        List<String> rationale = new ArrayList<>();
        List<ScoredComponent> scoredComponents = new ArrayList<>();
        scoreMetricComponents(metrics, rationale, scoredComponents);

        TrendResult sleepTrend = assessSleepTrend(metrics);
        TrendResult hrvTrend = assessHrvTrend(metrics);
        List<TrendAssessment> trends = List.of(sleepTrend.assessment(), hrvTrend.assessment());
        List<String> trendRationale = new ArrayList<>();
        trendRationale.add(sleepTrend.explanation());
        trendRationale.add(hrvTrend.explanation());
        addTrendComponent(scoredComponents, sleepTrend);
        addTrendComponent(scoredComponents, hrvTrend);

        List<MetricGroup> missingMetrics = missingMetrics(metrics, scoredComponents);
        List<HealthIssue> activeHealthIssues = metrics.activeHealthIssues();
        boolean healthRestDay = !activeHealthIssues.isEmpty();
        ScheduleExceptionResolver.Resolution resolution =
                scheduleExceptionResolver.resolve(date, scheduleExceptions);
        boolean noSessionDay = healthRestDay
                || resolution.restDay()
                || resolution.sport() == null;
        if (!noSessionDay) {
            List<MetricGroup> missingRequired = config.requiredMetrics().stream()
                    .filter(missingMetrics::contains)
                    .toList();
            if (!missingRequired.isEmpty()) {
                throw new MissingRequiredMetricsException(missingRequired);
            }
        }

        double totalWeight = scoredComponents.stream()
                .mapToDouble(ScoredComponent::weight)
                .sum();
        boolean noMetricData = totalWeight == 0.0;
        double weightedScore = scoredComponents.stream()
                .mapToDouble(component -> component.score() * component.weight())
                .sum();
        double rawScore = noMetricData ? NEUTRAL_SCORE : weightedScore / totalWeight;
        rawScore -= recentActivityPenalty(metrics.recentActivities(), date, rationale);
        int appFormulaScore = (int) Math.round(clamp(rawScore, 0.0, 100.0));

        Double providedReadiness = metrics.runalyzeReadiness();
        boolean useRunalyze = providedReadiness != null && Double.isFinite(providedReadiness);
        int score;
        ReadinessLevel readiness;
        ReadinessSource readinessSource;
        if (useRunalyze) {
            score = (int) Math.round(clamp(providedReadiness, 0.0, 100.0));
            readiness = classify(false, score);
            readinessSource = ReadinessSource.RUNALYZE;
        } else {
            score = appFormulaScore;
            readiness = classify(noMetricData, score);
            readinessSource = ReadinessSource.APP_FORMULA;
        }

        if (useRunalyze) {
            rationale.add(messages.format("rationale.runalyzeReadiness", providedReadiness));
            if (!missingMetrics.isEmpty()) {
                rationale.add(messages.format(
                        "rationale.missingOptional", messages.metricGroupLabels(missingMetrics)));
            }
        } else if (noMetricData) {
            rationale.add(messages.text("rationale.noMetrics"));
        } else if (!missingMetrics.isEmpty()) {
            rationale.add(messages.format(
                    "rationale.missingOptional", messages.metricGroupLabels(missingMetrics)));
        }
        rationale.addAll(trendRationale);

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

        SessionPlan plan;
        String summary;
        if (healthRestDay) {
            addHealthIssueRationale(activeHealthIssues, rationale);
            plan = new SessionPlan(true, null, null, null);
            summary = messages.text("summary.healthRestDay");
        } else {
            plan = planSession(date, readiness, rationale, resolution);
            summary = messages.recommendationSummary(
                    readiness,
                    plan.restDay(),
                    plan.primarySession(),
                    plan.omittedSession(),
                    plan.scheduleDeviation());
        }
        rationale.add(messages.text("rationale.disclaimer"));

        return new TrainingRecommendation(
                date,
                readiness,
                score,
                readinessSource,
                plan.restDay(),
                summary,
                rationale,
                components,
                trends,
                missingMetrics,
                plan.primarySession(),
                plan.omittedSession(),
                plan.scheduleDeviation(),
                List.of(),
                clock.instant(),
                activeHealthIssues);
    }

    private void addHealthIssueRationale(List<HealthIssue> issues, List<String> rationale) {
        rationale.add(messages.text("rationale.healthRestDay"));
        for (HealthIssue issue : issues) {
            String period = issue.endDate() == null
                    ? messages.format("rationale.healthIssue.period.open", issue.startDate())
                    : messages.format(
                            "rationale.healthIssue.period.closed",
                            issue.startDate(),
                            issue.endDate());
            rationale.add(messages.format(
                    "rationale.healthIssue", issue.displayType(), issue.title(), period));
        }
    }

    private void scoreMetricComponents(
            TrainingMetrics metrics,
            List<String> rationale,
            List<ScoredComponent> scoredComponents) {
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
                    ReadinessComponentType.TRAINING_LOAD,
                    score.score(),
                    config.loadWeight(),
                    score.assessment()));
        }
    }

    private SessionPlan planSession(
            LocalDate date,
            ReadinessLevel readiness,
            List<String> rationale,
            ScheduleExceptionResolver.Resolution resolution) {
        DayOfWeek day = date.getDayOfWeek();
        if (resolution.restDay()) {
            rationale.add(messages.format("rationale.weeklyRhythm.restDay", messages.dayLabel(day)));
            return new SessionPlan(true, null, null, null);
        }
        ScheduleDeviation deviation = resolution.deviation();
        if (resolution.sport() == null) {
            rationale.add(messages.format("rationale.weeklyRhythm.session",
                    messages.sportLabel(deviation.sourceSport()), messages.dayLabel(day)));
            rationale.add(deviation.explanation());
            return new SessionPlan(false, null, null, deviation);
        }
        Sport sport = resolution.sport();
        SessionSuggestion baseline = DefaultBaseline.templateFor(sport, messages);
        if (deviation == null) {
            rationale.add(messages.format(
                    "rationale.weeklyRhythm.session", messages.sportLabel(sport), messages.dayLabel(day)));
        } else {
            if (deviation.outcome() == ScheduleExceptionOutcome.SUBSTITUTE) {
                rationale.add(messages.format("rationale.weeklyRhythm.session",
                        messages.sportLabel(deviation.sourceSport()), messages.dayLabel(day)));
            }
            rationale.add(deviation.explanation());
        }
        rationale.add(DefaultBaseline.provisionalNotice(messages));
        boolean omit = (readiness == ReadinessLevel.LOW || readiness == ReadinessLevel.UNKNOWN)
                && doseAdjustmentConfig.lowReadinessAction() == LowReadinessAction.OMIT;
        if (omit) {
            SessionOmission omission = ReadinessDoseAdjuster.omitForReadiness(baseline, readiness, messages);
            omission.adjustmentReasons().stream()
                    .map(reason -> reason.explanation())
                    .forEach(rationale::add);
            return new SessionPlan(false, null, omission, deviation);
        }
        SessionSuggestion session = ReadinessDoseAdjuster.adjust(baseline, readiness, messages);
        session.adjustmentReasons().stream()
                .map(reason -> reason.explanation())
                .forEach(rationale::add);
        return new SessionPlan(false, session, null, deviation);
    }

    private void addTrendComponent(List<ScoredComponent> scoredComponents, TrendResult trend) {
        if (trend.component() != null) {
            scoredComponents.add(trend.component());
        }
    }

    private TrendResult assessSleepTrend(TrainingMetrics metrics) {
        SleepHistory history = metrics.sleepHistory();
        List<SleepMetrics> nights = history == null ? List.of() : history.nights();
        return assessTrend(
                metrics.date(),
                ReadinessComponentType.SLEEP_TREND,
                "rationale.sleepTrend",
                nights,
                SleepMetrics::date,
                night -> night.durationHours() != null || night.qualityScore() != null,
                config.sleepTrendWeight(),
                validDays -> {
                    double averageScore = validDays.values().stream()
                            .mapToDouble(this::sleepScore)
                            .average()
                            .orElse(0.0);
                    String explanation = messages.format(
                            "rationale.sleepTrend.available",
                            validDays.size(),
                            TrendWindow.DAYS,
                            averageScore,
                            sleepTrendTendency(averageScore));
                    return new TrendValue(true, averageScore, explanation);
                });
    }

    private TrendResult assessHrvTrend(TrainingMetrics metrics) {
        HrvHistory history = metrics.hrvHistory();
        List<HrvMetrics> measurements = history == null ? List.of() : history.measurements();
        return assessTrend(
                metrics.date(),
                ReadinessComponentType.HRV_TREND,
                "rationale.hrvTrend",
                measurements,
                HrvMetrics::date,
                measurement -> measurement.rmssdMs() != null && Double.isFinite(measurement.rmssdMs()),
                config.hrvTrendWeight(),
                validDays -> {
                    Double baseline = hrvBaseline(history, metrics.hrv());
                    if (baseline == null) {
                        String explanation = messages.format(
                                "rationale.hrvTrend.unavailable.baseline",
                                validDays.size(),
                                TrendWindow.DAYS);
                        return new TrendValue(false, 0.0, explanation);
                    }
                    double averageRmssd = validDays.values().stream()
                            .mapToDouble(HrvMetrics::rmssdMs)
                            .average()
                            .orElse(0.0);
                    double ratio = averageRmssd / baseline;
                    HrvRatio rated = rateHrvRatio(ratio);
                    String explanation = messages.format(
                            "rationale.hrvTrend.available",
                            validDays.size(),
                            TrendWindow.DAYS,
                            averageRmssd,
                            baseline,
                            ratio,
                            rated.assessment());
                    return new TrendValue(true, rated.score(), explanation);
                });
    }

    private <T> TrendResult assessTrend(
            LocalDate today,
            ReadinessComponentType type,
            String messagePrefix,
            List<T> records,
            Function<T, LocalDate> dateOf,
            Predicate<T> isValid,
            double weight,
            Function<Map<LocalDate, T>, TrendValue> evaluator) {
        if (today == null) {
            return unavailableTrend(
                    type, 0, messages.text(messagePrefix + ".unavailable.referenceDate"));
        }
        LocalDate windowStart = TrendWindow.start(today);
        LocalDate windowEnd = TrendWindow.end(today);
        Map<LocalDate, T> validDays = new LinkedHashMap<>();
        for (T record : records) {
            if (record == null) {
                continue;
            }
            LocalDate recordDate = dateOf.apply(record);
            if (recordDate == null
                    || recordDate.isBefore(windowStart)
                    || recordDate.isAfter(windowEnd)
                    || !isValid.test(record)) {
                continue;
            }
            validDays.putIfAbsent(recordDate, record);
        }
        int validCount = validDays.size();
        if (validCount < config.trendMinValidDays()) {
            String explanation = messages.format(
                    messagePrefix + ".unavailable.coverage",
                    validCount,
                    TrendWindow.DAYS,
                    config.trendMinValidDays());
            return unavailableTrend(type, validCount, explanation);
        }
        TrendValue value = evaluator.apply(validDays);
        if (!value.available()) {
            return unavailableTrend(type, validCount, value.explanation());
        }
        TrendAssessment assessment = new TrendAssessment(
                type,
                true,
                validCount,
                TrendWindow.DAYS,
                config.trendMinValidDays(),
                value.explanation());
        ScoredComponent component = new ScoredComponent(
                type, value.score(), weight, value.explanation());
        return new TrendResult(assessment, component, value.explanation());
    }

    private Double hrvBaseline(HrvHistory history, HrvMetrics todayHrv) {
        if (history != null && history.baselineMs() != null
                && Double.isFinite(history.baselineMs()) && history.baselineMs() > 0) {
            return history.baselineMs();
        }
        if (todayHrv != null && todayHrv.baselineMs() != null
                && Double.isFinite(todayHrv.baselineMs()) && todayHrv.baselineMs() > 0) {
            return todayHrv.baselineMs();
        }
        return null;
    }

    private TrendResult unavailableTrend(
            ReadinessComponentType type, int validDays, String explanation) {
        TrendAssessment assessment = new TrendAssessment(
                type,
                false,
                validDays,
                TrendWindow.DAYS,
                config.trendMinValidDays(),
                explanation);
        return new TrendResult(assessment, null, explanation);
    }

    private String sleepTrendTendency(double averageScore) {
        if (averageScore >= 80.0) {
            return messages.text("trend.sleepTendency.POSITIVE");
        }
        if (averageScore >= 55.0) {
            return messages.text("trend.sleepTendency.STABLE");
        }
        return messages.text("trend.sleepTendency.LOW");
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

    private ComponentScore scoreSleep(SleepMetrics sleep, List<String> rationale) {
        Double quality = sleep.qualityScore();
        Double duration = sleep.durationHours();

        double score = sleepScore(sleep);
        String assessment;
        if (quality != null && duration != null) {
            assessment = messages.format("assessment.sleep.full", duration, quality);
        } else if (quality != null) {
            assessment = messages.format("assessment.sleep.qualityOnly", quality);
        } else {
            assessment = messages.format("assessment.sleep.durationOnly", duration);
        }
        rationale.add(assessment);
        return new ComponentScore(score, assessment);
    }

    private double sleepScore(SleepMetrics sleep) {
        Double quality = sleep.qualityScore();
        Double duration = sleep.durationHours();
        if (quality != null && duration != null) {
            return (clamp(quality, 0.0, 100.0) + durationScore(duration)) / 2.0;
        }
        if (quality != null) {
            return clamp(quality, 0.0, 100.0);
        }
        return durationScore(duration);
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
        HrvRatio rated = rateHrvRatio(ratio);
        String text = messages.format(
                "assessment.hrv",
                hrv.rmssdMs(), hrv.baselineMs(), ratio, rated.assessment());
        rationale.add(text);
        return new ComponentScore(rated.score(), text);
    }

    private HrvRatio rateHrvRatio(double ratio) {
        if (ratio >= 1.1) {
            return new HrvRatio(100.0, messages.text("hrv.ratio.CLEARLY_ABOVE"));
        }
        if (ratio >= 1.0) {
            return new HrvRatio(90.0, messages.text("hrv.ratio.AT_OR_ABOVE"));
        }
        if (ratio >= 0.95) {
            return new HrvRatio(75.0, messages.text("hrv.ratio.SLIGHTLY_BELOW"));
        }
        if (ratio >= 0.90) {
            return new HrvRatio(55.0, messages.text("hrv.ratio.BELOW"));
        }
        return new HrvRatio(30.0, messages.text("hrv.ratio.CLEARLY_BELOW"));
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
            String text = messages.format(
                    "assessment.tsb", tsb, tsbAssessment(tsb));
            rationale.add(text);
            assessments.add(text);
        }
        if (acwr != null) {
            sum += acwrScore(acwr);
            components++;
            String text = messages.format(
                    "assessment.acwr", acwr, acwrAssessment(acwr));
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
            return messages.text("tsb.FRESH");
        }
        if (tsb >= 0.0) {
            return messages.text("tsb.BALANCED");
        }
        if (tsb >= -10.0) {
            return messages.text("tsb.MODERATELY_FATIGUED");
        }
        if (tsb >= -20.0) {
            return messages.text("tsb.FATIGUED");
        }
        return messages.text("tsb.HEAVILY_FATIGUED");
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
            return messages.text("acwr.BELOW_OPTIMAL");
        }
        if (acwr <= 1.3) {
            return messages.text("acwr.OPTIMAL");
        }
        if (acwr <= 1.5) {
            return messages.text("acwr.ELEVATED_RISK");
        }
        return messages.text("acwr.HIGH_RISK");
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
            rationale.add(messages.text("rationale.hardSession"));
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

    private double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    private record ComponentScore(double score, String assessment) {
    }

    private record HrvRatio(double score, String assessment) {
    }

    private record TrendValue(boolean available, double score, String explanation) {
    }

    private record TrendResult(
            TrendAssessment assessment, ScoredComponent component, String explanation) {
    }

    private record ScoredComponent(
            ReadinessComponentType type, double score, double weight, String assessment) {
    }

    private record SessionPlan(
            boolean restDay,
            SessionSuggestion primarySession,
            SessionOmission omittedSession,
            ScheduleDeviation scheduleDeviation) {
    }
}
