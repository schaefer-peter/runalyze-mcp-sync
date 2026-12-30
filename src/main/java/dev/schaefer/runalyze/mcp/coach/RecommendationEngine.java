package dev.schaefer.runalyze.mcp.coach;

import dev.schaefer.runalyze.mcp.config.CoachLanguage;
import dev.schaefer.runalyze.mcp.config.DoseAdjustmentConfig;
import dev.schaefer.runalyze.mcp.config.LowReadinessAction;
import dev.schaefer.runalyze.mcp.config.ReadinessConfig;
import dev.schaefer.runalyze.mcp.config.WeeklyRhythm;
import dev.schaefer.runalyze.mcp.domain.ActivitySummary;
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
    private static final int TREND_WINDOW_DAYS = 7;
    private static final ReadinessConfig DEFAULT_CONFIG = ReadinessConfig.defaults();

    private final ReadinessConfig config;
    private final WeeklyRhythm weeklyRhythm;
    private final DoseAdjustmentConfig doseAdjustmentConfig;
    private final ScheduleExceptionResolver scheduleExceptionResolver;
    private final Clock clock;
    private final CoachMessages messages;

    /**
     * Creates an engine with the provisional default readiness settings, weekly rhythm
     * and default German language.
     */
    public RecommendationEngine() {
        this(DEFAULT_CONFIG, WeeklyRhythm.defaults(), DoseAdjustmentConfig.defaults(),
                Clock.systemUTC(), CoachLanguage.GERMAN);
    }

    /**
     * Creates an engine with the given validated readiness configuration and default rhythm.
     *
     * @param config readiness configuration, must not be {@code null}
     */
    public RecommendationEngine(ReadinessConfig config) {
        this(config, WeeklyRhythm.defaults(), DoseAdjustmentConfig.defaults(),
                Clock.systemUTC(), CoachLanguage.GERMAN);
    }

    /**
     * Creates an engine with the given validated readiness configuration and language.
     *
     * @param config   readiness configuration, must not be {@code null}
     * @param language language of user-facing recommendation text
     */
    public RecommendationEngine(ReadinessConfig config, CoachLanguage language) {
        this(config, WeeklyRhythm.defaults(), DoseAdjustmentConfig.defaults(),
                Clock.systemUTC(), language);
    }

    /**
     * Creates an engine with the given validated readiness configuration and weekly rhythm.
     *
     * @param config       readiness configuration, must not be {@code null}
     * @param weeklyRhythm hard per-weekday rhythm, must not be {@code null}
     */
    public RecommendationEngine(ReadinessConfig config, WeeklyRhythm weeklyRhythm) {
        this(config, weeklyRhythm, DoseAdjustmentConfig.defaults(),
                Clock.systemUTC(), CoachLanguage.GERMAN);
    }

    /**
     * Creates an engine with the given validated readiness configuration, weekly rhythm
     * and language.
     *
     * @param config       readiness configuration, must not be {@code null}
     * @param weeklyRhythm hard per-weekday rhythm, must not be {@code null}
     * @param language     language of user-facing recommendation text
     */
    public RecommendationEngine(
            ReadinessConfig config, WeeklyRhythm weeklyRhythm, CoachLanguage language) {
        this(config, weeklyRhythm, DoseAdjustmentConfig.defaults(), Clock.systemUTC(), language);
    }

    /**
     * Creates an engine with the given validated configuration and system clock.
     *
     * @param config              readiness configuration, must not be {@code null}
     * @param weeklyRhythm        hard per-weekday rhythm, must not be {@code null}
     * @param doseAdjustmentConfig readiness-driven dose adjustment configuration, must not be {@code null}
     */
    public RecommendationEngine(
            ReadinessConfig config,
            WeeklyRhythm weeklyRhythm,
            DoseAdjustmentConfig doseAdjustmentConfig) {
        this(config, weeklyRhythm, doseAdjustmentConfig, Clock.systemUTC(), CoachLanguage.GERMAN);
    }

    /**
     * Creates an engine with the given validated configuration and clock in German.
     *
     * @param config              readiness configuration, must not be {@code null}
     * @param weeklyRhythm        hard per-weekday rhythm, must not be {@code null}
     * @param doseAdjustmentConfig readiness-driven dose adjustment configuration, must not be {@code null}
     * @param clock               logical clock used for generation timestamps
     */
    public RecommendationEngine(
            ReadinessConfig config,
            WeeklyRhythm weeklyRhythm,
            DoseAdjustmentConfig doseAdjustmentConfig,
            Clock clock) {
        this(config, weeklyRhythm, doseAdjustmentConfig, clock, CoachLanguage.GERMAN);
    }

    /**
     * Creates an engine with the given validated configuration, language and system clock.
     *
     * @param config              readiness configuration, must not be {@code null}
     * @param weeklyRhythm        hard per-weekday rhythm, must not be {@code null}
     * @param doseAdjustmentConfig readiness-driven dose adjustment configuration, must not be {@code null}
     * @param language            language of user-facing recommendation text
     */
    public RecommendationEngine(
            ReadinessConfig config,
            WeeklyRhythm weeklyRhythm,
            DoseAdjustmentConfig doseAdjustmentConfig,
            CoachLanguage language) {
        this(config, weeklyRhythm, doseAdjustmentConfig, Clock.systemUTC(), language);
    }

    /**
     * Creates an engine with the given validated configuration and clock.
     *
     * @param config              readiness configuration, must not be {@code null}
     * @param weeklyRhythm        hard per-weekday rhythm, must not be {@code null}
     * @param doseAdjustmentConfig readiness-driven dose adjustment configuration, must not be {@code null}
     * @param clock               logical clock used for generation timestamps
     * @param language            language of user-facing recommendation text
     */
    @Inject
    public RecommendationEngine(
            ReadinessConfig config,
            WeeklyRhythm weeklyRhythm,
            DoseAdjustmentConfig doseAdjustmentConfig,
            Clock clock,
            CoachLanguage language) {
        this.config = config;
        this.weeklyRhythm = weeklyRhythm;
        this.doseAdjustmentConfig = doseAdjustmentConfig;
        this.messages = new CoachMessages(language == null ? CoachLanguage.GERMAN : language);
        this.scheduleExceptionResolver = new ScheduleExceptionResolver(weeklyRhythm, messages);
        this.clock = clock;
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

        TrendResult sleepTrend = assessSleepTrend(metrics);
        TrendResult hrvTrend = assessHrvTrend(metrics);
        List<TrendAssessment> trends = List.of(sleepTrend.assessment(), hrvTrend.assessment());
        List<String> trendRationale = new ArrayList<>();
        trendRationale.add(sleepTrend.explanation());
        trendRationale.add(hrvTrend.explanation());
        addTrendComponent(scoredComponents, sleepTrend);
        addTrendComponent(scoredComponents, hrvTrend);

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
                    metrics, providedReadiness, missingMetrics, trends, trendRationale, scheduleExceptions);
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
            rationale.add(messages.text("rationale.noMetrics"));
        } else if (!missingMetrics.isEmpty()) {
            rationale.add(messages.format("rationale.missingOptional", missingLabels(missingMetrics)));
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

        SessionPlan plan = planSession(date, readiness, rationale, scheduleExceptions);

        return new TrainingRecommendation(
                date,
                readiness,
                score,
                ReadinessSource.APP_FORMULA,
                plan.restDay(),
                summaryFor(readiness, plan),
                rationale,
                components,
                trends,
                missingMetrics,
                plan.primarySession(),
                plan.omittedSession(),
                plan.scheduleDeviation(),
                List.of(),
                clock.instant());
    }

    private TrainingRecommendation recommendFromRunalyze(
            TrainingMetrics metrics,
            double providedReadiness,
            List<MetricGroup> missingMetrics,
            List<TrendAssessment> trends,
            List<String> trendRationale,
            List<ScheduleExceptionEntry> scheduleExceptions) {
        int score = (int) Math.round(clamp(providedReadiness, 0.0, 100.0));
        ReadinessLevel readiness = classify(false, score);
        List<String> rationale = new ArrayList<>();
        rationale.add(messages.format("rationale.runalyzeReadiness", providedReadiness));
        if (!missingMetrics.isEmpty()) {
            rationale.add(messages.format("rationale.missingOptional", missingLabels(missingMetrics)));
        }
        rationale.addAll(trendRationale);
        SessionPlan plan = planSession(metrics.date(), readiness, rationale, scheduleExceptions);
        return new TrainingRecommendation(
                metrics.date(),
                readiness,
                score,
                ReadinessSource.RUNALYZE,
                plan.restDay(),
                summaryFor(readiness, plan),
                rationale,
                List.of(),
                trends,
                missingMetrics,
                plan.primarySession(),
                plan.omittedSession(),
                plan.scheduleDeviation(),
                List.of(),
                clock.instant());
    }

    private SessionPlan planSession(
            LocalDate date,
            ReadinessLevel readiness,
            List<String> rationale,
            List<ScheduleExceptionEntry> scheduleExceptions) {
        DayOfWeek day = date.getDayOfWeek();
        ScheduleExceptionResolver.Resolution resolution =
                scheduleExceptionResolver.resolve(date, scheduleExceptions);
        if (resolution.restDay()) {
            rationale.add(messages.format("rationale.weeklyRhythm.restDay", dayLabel(day)));
            return new SessionPlan(true, null, null, null);
        }
        ScheduleDeviation deviation = resolution.deviation();
        if (resolution.sport() == null) {
            rationale.add(messages.format("rationale.weeklyRhythm.session",
                    sportLabel(deviation.sourceSport()), dayLabel(day)));
            rationale.add(deviation.explanation());
            return new SessionPlan(false, null, null, deviation);
        }
        Sport sport = resolution.sport();
        SessionSuggestion baseline = DefaultBaseline.templateFor(sport, messages);
        if (deviation == null) {
            rationale.add(messages.format("rationale.weeklyRhythm.session", sportLabel(sport), dayLabel(day)));
        } else {
            if (deviation.outcome() == ScheduleExceptionOutcome.SUBSTITUTE) {
                rationale.add(messages.format("rationale.weeklyRhythm.session",
                        sportLabel(deviation.sourceSport()), dayLabel(day)));
            }
            rationale.add(deviation.explanation());
        }
        rationale.add(DefaultBaseline.provisionalNotice(messages));
        if (readiness == ReadinessLevel.LOW
                && doseAdjustmentConfig.lowReadinessAction() == LowReadinessAction.OMIT) {
            SessionOmission omission = ReadinessDoseAdjuster.omitForLowReadiness(baseline, messages);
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
        LocalDate today = metrics.date();
        if (today == null) {
            return unavailableTrend(
                    ReadinessComponentType.SLEEP_TREND, 0,
                    messages.text("rationale.sleepTrend.unavailable.referenceDate"));
        }
        LocalDate windowStart = today.minusDays(TREND_WINDOW_DAYS);
        LocalDate windowEnd = today.minusDays(1);
        Map<LocalDate, SleepMetrics> validNights = new LinkedHashMap<>();
        SleepHistory history = metrics.sleepHistory();
        if (history != null) {
            for (SleepMetrics night : history.nights()) {
                if (night == null || night.date() == null) {
                    continue;
                }
                if (night.date().isBefore(windowStart) || night.date().isAfter(windowEnd)) {
                    continue;
                }
                if (night.durationHours() == null && night.qualityScore() == null) {
                    continue;
                }
                validNights.putIfAbsent(night.date(), night);
            }
        }
        int validDays = validNights.size();
        if (validDays < config.trendMinValidDays()) {
            String explanation = messages.format(
                    "rationale.sleepTrend.unavailable.coverage",
                    validDays, TREND_WINDOW_DAYS, config.trendMinValidDays());
            return unavailableTrend(ReadinessComponentType.SLEEP_TREND, validDays, explanation);
        }
        double averageScore = validNights.values().stream()
                .mapToDouble(this::sleepScore)
                .average()
                .orElse(0.0);
        String explanation = messages.format(
                "rationale.sleepTrend.available",
                validDays, TREND_WINDOW_DAYS, averageScore, sleepTrendTendency(averageScore));
        TrendAssessment assessment = new TrendAssessment(
                ReadinessComponentType.SLEEP_TREND,
                true,
                validDays,
                TREND_WINDOW_DAYS,
                config.trendMinValidDays(),
                explanation);
        ScoredComponent component = new ScoredComponent(
                ReadinessComponentType.SLEEP_TREND,
                averageScore,
                config.sleepTrendWeight(),
                explanation);
        return new TrendResult(assessment, component, explanation);
    }

    private TrendResult assessHrvTrend(TrainingMetrics metrics) {
        LocalDate today = metrics.date();
        if (today == null) {
            return unavailableTrend(
                    ReadinessComponentType.HRV_TREND, 0,
                    messages.text("rationale.hrvTrend.unavailable.referenceDate"));
        }
        LocalDate windowStart = today.minusDays(TREND_WINDOW_DAYS);
        LocalDate windowEnd = today.minusDays(1);
        Map<LocalDate, HrvMetrics> validDays = new LinkedHashMap<>();
        HrvHistory history = metrics.hrvHistory();
        if (history != null) {
            for (HrvMetrics measurement : history.measurements()) {
                if (measurement == null || measurement.date() == null) {
                    continue;
                }
                if (measurement.date().isBefore(windowStart)
                        || measurement.date().isAfter(windowEnd)) {
                    continue;
                }
                if (measurement.rmssdMs() == null || !Double.isFinite(measurement.rmssdMs())) {
                    continue;
                }
                validDays.putIfAbsent(measurement.date(), measurement);
            }
        }
        int validCount = validDays.size();
        if (validCount < config.trendMinValidDays()) {
            String explanation = messages.format(
                    "rationale.hrvTrend.unavailable.coverage",
                    validCount, TREND_WINDOW_DAYS, config.trendMinValidDays());
            return unavailableTrend(ReadinessComponentType.HRV_TREND, validCount, explanation);
        }
        Double baseline = hrvBaseline(history, metrics.hrv());
        if (baseline == null) {
            String explanation = messages.format(
                    "rationale.hrvTrend.unavailable.baseline",
                    validCount, TREND_WINDOW_DAYS);
            return unavailableTrend(ReadinessComponentType.HRV_TREND, validCount, explanation);
        }
        double averageRmssd = validDays.values().stream()
                .mapToDouble(HrvMetrics::rmssdMs)
                .average()
                .orElse(0.0);
        double ratio = averageRmssd / baseline;
        HrvRatio rated = rateHrvRatio(ratio);
        String explanation = messages.format(
                "rationale.hrvTrend.available",
                validCount, TREND_WINDOW_DAYS, averageRmssd, baseline, ratio, rated.assessment());
        TrendAssessment assessment = new TrendAssessment(
                ReadinessComponentType.HRV_TREND,
                true,
                validCount,
                TREND_WINDOW_DAYS,
                config.trendMinValidDays(),
                explanation);
        ScoredComponent component = new ScoredComponent(
                ReadinessComponentType.HRV_TREND,
                rated.score(),
                config.hrvTrendWeight(),
                explanation);
        return new TrendResult(assessment, component, explanation);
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
                TREND_WINDOW_DAYS,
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

    private String missingLabels(List<MetricGroup> missing) {
        return missing.stream()
                .map(group -> messages.text("metricGroup." + group.name()))
                .reduce((left, right) -> left + ", " + right)
                .orElse("");
    }

    private String sportLabel(Sport sport) {
        return messages.text("sport." + sport.name());
    }

    private String dayLabel(DayOfWeek day) {
        return messages.text("day." + day.name());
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

    private String summaryFor(ReadinessLevel readiness, SessionPlan plan) {
        if (plan.restDay()) {
            return messages.text("summary.restDay");
        }
        ScheduleDeviation deviation = plan.scheduleDeviation();
        if (plan.omittedSession() != null) {
            String sport = sportLabel(plan.omittedSession().sport());
            if (deviation != null) {
                return messages.format("summary.session.omitted.scheduleException", sport);
            }
            return messages.format("summary.session.omitted.lowReadiness", sport);
        }
        if (plan.primarySession() == null && deviation != null) {
            if (deviation.outcome() == ScheduleExceptionOutcome.MOVE) {
                return messages.format(
                        "summary.exception.moveSource",
                        sportLabel(deviation.sourceSport()), deviation.targetDate());
            }
            return messages.format("summary.exception.skip", sportLabel(deviation.sourceSport()));
        }
        if (deviation != null && deviation.outcome() == ScheduleExceptionOutcome.SUBSTITUTE) {
            return messages.format(
                    "summary.exception.substitute",
                    sportLabel(deviation.sourceSport()),
                    sportLabel(deviation.effectiveSport()));
        }
        if (deviation != null && deviation.outcome() == ScheduleExceptionOutcome.MOVE) {
            return messages.format(
                    "summary.exception.moveTarget",
                    sportLabel(deviation.sourceSport()), deviation.exceptionDate());
        }
        return messages.text("summary.readiness." + readiness.name());
    }

    private double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    private record ComponentScore(double score, String assessment) {
    }

    private record HrvRatio(double score, String assessment) {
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
