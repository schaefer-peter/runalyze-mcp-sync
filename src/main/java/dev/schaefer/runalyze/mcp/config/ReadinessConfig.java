package dev.schaefer.runalyze.mcp.config;

import dev.schaefer.runalyze.mcp.domain.MetricGroup;
import dev.schaefer.runalyze.mcp.domain.TrendWindow;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;

/**
 * Validated configuration of the app readiness formula.
 *
 * <p>The defaults are explicitly provisional coaching heuristics, not validated training
 * science. Invalid values reject construction so a bad deployment cannot start.
 *
 * @param sleepWeight              weight of today's sleep component
 * @param hrvWeight                weight of today's HRV component
 * @param loadWeight               weight of the training load component
 * @param sleepTrendWeight         weight of the seven-day sleep trend component
 * @param hrvTrendWeight           weight of the seven-day HRV trend component
 * @param highThreshold            minimum score for high readiness
 * @param moderateThreshold        minimum score for moderate readiness
 * @param hardSessionPenalty       score penalty for a hard session within the last 24 hours
 * @param hardSessionDurationMinutes duration threshold that marks a recent session as hard
 * @param hardSessionLoadThreshold training load threshold that marks a recent session as hard
 * @param trendMinValidDays        minimum valid days required for a trend component
 * @param requiredMetrics          metric groups that must be available before publication
 */
public record ReadinessConfig(
        double sleepWeight,
        double hrvWeight,
        double loadWeight,
        double sleepTrendWeight,
        double hrvTrendWeight,
        int highThreshold,
        int moderateThreshold,
        double hardSessionPenalty,
        int hardSessionDurationMinutes,
        double hardSessionLoadThreshold,
        int trendMinValidDays,
        List<MetricGroup> requiredMetrics) {

    /** Default sleep weight. */
    public static final String DEFAULT_SLEEP_WEIGHT = "0.30";
    /** Default HRV weight. */
    public static final String DEFAULT_HRV_WEIGHT = "0.35";
    /** Default training load weight. */
    public static final String DEFAULT_LOAD_WEIGHT = "0.35";
    /** Default sleep trend weight. */
    public static final String DEFAULT_SLEEP_TREND_WEIGHT = "0.10";
    /** Default HRV trend weight. */
    public static final String DEFAULT_HRV_TREND_WEIGHT = "0.10";
    /** Default high-readiness threshold. */
    public static final String DEFAULT_HIGH_THRESHOLD = "80";
    /** Default moderate-readiness threshold. */
    public static final String DEFAULT_MODERATE_THRESHOLD = "55";
    /** Default hard-session penalty. */
    public static final String DEFAULT_HARD_SESSION_PENALTY = "10";
    /** Default hard-session duration threshold in minutes. */
    public static final String DEFAULT_HARD_SESSION_DURATION_MINUTES = "90";
    /** Default hard-session training load threshold. */
    public static final String DEFAULT_HARD_SESSION_LOAD_THRESHOLD = "100";
    /** Default minimum valid trend days. */
    public static final String DEFAULT_TREND_MIN_VALID_DAYS = "4";
    /** Default required metric groups. */
    public static final String DEFAULT_REQUIRED_METRICS = "sleep,hrv";

    public ReadinessConfig {
        validateWeight("sleepWeight", sleepWeight);
        validateWeight("hrvWeight", hrvWeight);
        validateWeight("loadWeight", loadWeight);
        validateWeight("sleepTrendWeight", sleepTrendWeight);
        validateWeight("hrvTrendWeight", hrvTrendWeight);
        double totalWeight = sleepWeight + hrvWeight + loadWeight + sleepTrendWeight + hrvTrendWeight;
        if (totalWeight <= 0.0) {
            throw new IllegalArgumentException("At least one readiness component weight must be greater than zero");
        }
        if (highThreshold < 0 || highThreshold > 100) {
            throw new IllegalArgumentException("highThreshold must be between 0 and 100");
        }
        if (moderateThreshold < 0 || moderateThreshold > 100) {
            throw new IllegalArgumentException("moderateThreshold must be between 0 and 100");
        }
        if (moderateThreshold >= highThreshold) {
            throw new IllegalArgumentException("moderateThreshold must be lower than highThreshold");
        }
        if (!Double.isFinite(hardSessionPenalty) || hardSessionPenalty < 0.0) {
            throw new IllegalArgumentException("hardSessionPenalty must be a finite number >= 0");
        }
        if (hardSessionDurationMinutes <= 0) {
            throw new IllegalArgumentException("hardSessionDurationMinutes must be greater than zero");
        }
        if (!Double.isFinite(hardSessionLoadThreshold) || hardSessionLoadThreshold <= 0.0) {
            throw new IllegalArgumentException("hardSessionLoadThreshold must be a finite number > 0");
        }
        if (trendMinValidDays < 1 || trendMinValidDays > TrendWindow.DAYS) {
            throw new IllegalArgumentException("trendMinValidDays must be between 1 and " + TrendWindow.DAYS);
        }
        if (requiredMetrics == null) {
            throw new IllegalArgumentException("requiredMetrics must not be null");
        }
        if (requiredMetrics.stream().anyMatch(Objects::isNull)) {
            throw new IllegalArgumentException("requiredMetrics must not contain null entries");
        }
        if (new HashSet<>(requiredMetrics).size() != requiredMetrics.size()) {
            throw new IllegalArgumentException("requiredMetrics must not contain duplicates");
        }
        requiredMetrics = List.copyOf(requiredMetrics);
    }

    /**
     * Returns the provisional default configuration.
     *
     * @return default readiness configuration
     */
    public static ReadinessConfig defaults() {
        return new ReadinessConfig(
                Double.parseDouble(DEFAULT_SLEEP_WEIGHT),
                Double.parseDouble(DEFAULT_HRV_WEIGHT),
                Double.parseDouble(DEFAULT_LOAD_WEIGHT),
                Double.parseDouble(DEFAULT_SLEEP_TREND_WEIGHT),
                Double.parseDouble(DEFAULT_HRV_TREND_WEIGHT),
                Integer.parseInt(DEFAULT_HIGH_THRESHOLD),
                Integer.parseInt(DEFAULT_MODERATE_THRESHOLD),
                Double.parseDouble(DEFAULT_HARD_SESSION_PENALTY),
                Integer.parseInt(DEFAULT_HARD_SESSION_DURATION_MINUTES),
                Double.parseDouble(DEFAULT_HARD_SESSION_LOAD_THRESHOLD),
                Integer.parseInt(DEFAULT_TREND_MIN_VALID_DAYS),
                MetricGroup.parseList(DEFAULT_REQUIRED_METRICS));
    }

    private static void validateWeight(String name, double value) {
        if (!Double.isFinite(value) || value < 0.0) {
            throw new IllegalArgumentException(name + " must be a finite number >= 0");
        }
    }
}
