package dev.schaefer.runalyze.mcp.config;

import java.time.Clock;
import java.util.Objects;

/**
 * Validated collaborator settings for the recommendation engine.
 *
 * @param readinessConfig      readiness formula configuration
 * @param weeklyRhythm         hard per-weekday training rhythm
 * @param doseAdjustmentConfig readiness-driven dose adjustment configuration
 * @param clock                logical clock used for generation timestamps
 * @param language             language of user-facing recommendation text
 */
public record RecommendationEngineSettings(
        ReadinessConfig readinessConfig,
        WeeklyRhythm weeklyRhythm,
        DoseAdjustmentConfig doseAdjustmentConfig,
        Clock clock,
        CoachLanguage language) {

    public RecommendationEngineSettings {
        Objects.requireNonNull(readinessConfig, "readinessConfig must not be null");
        Objects.requireNonNull(weeklyRhythm, "weeklyRhythm must not be null");
        Objects.requireNonNull(doseAdjustmentConfig, "doseAdjustmentConfig must not be null");
        Objects.requireNonNull(clock, "clock must not be null");
        Objects.requireNonNull(language, "language must not be null");
    }

    /**
     * Returns settings with all provisional defaults and the system UTC clock.
     *
     * @return default engine settings
     */
    public static RecommendationEngineSettings defaults() {
        return new RecommendationEngineSettings(
                ReadinessConfig.defaults(),
                WeeklyRhythm.defaults(),
                DoseAdjustmentConfig.defaults(),
                Clock.systemUTC(),
                CoachLanguage.GERMAN);
    }

    /**
     * Creates a builder pre-populated with the provisional defaults.
     *
     * @return settings builder
     */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * Fluent builder for engine settings.
     */
    public static final class Builder {

        private ReadinessConfig readinessConfig = ReadinessConfig.defaults();
        private WeeklyRhythm weeklyRhythm = WeeklyRhythm.defaults();
        private DoseAdjustmentConfig doseAdjustmentConfig = DoseAdjustmentConfig.defaults();
        private Clock clock = Clock.systemUTC();
        private CoachLanguage language = CoachLanguage.GERMAN;

        private Builder() {
        }

        /**
         * Sets the readiness configuration.
         *
         * @param value readiness configuration
         * @return this builder
         */
        public Builder readinessConfig(ReadinessConfig value) {
            this.readinessConfig = value;
            return this;
        }

        /**
         * Sets the weekly rhythm.
         *
         * @param value weekly rhythm
         * @return this builder
         */
        public Builder weeklyRhythm(WeeklyRhythm value) {
            this.weeklyRhythm = value;
            return this;
        }

        /**
         * Sets the dose adjustment configuration.
         *
         * @param value dose adjustment configuration
         * @return this builder
         */
        public Builder doseAdjustmentConfig(DoseAdjustmentConfig value) {
            this.doseAdjustmentConfig = value;
            return this;
        }

        /**
         * Sets the logical clock.
         *
         * @param value logical clock
         * @return this builder
         */
        public Builder clock(Clock value) {
            this.clock = value;
            return this;
        }

        /**
         * Sets the recommendation text language.
         *
         * @param value language
         * @return this builder
         */
        public Builder language(CoachLanguage value) {
            this.language = value;
            return this;
        }

        /**
         * Builds the immutable settings record.
         *
         * @return engine settings
         */
        public RecommendationEngineSettings build() {
            return new RecommendationEngineSettings(
                    readinessConfig, weeklyRhythm, doseAdjustmentConfig, clock, language);
        }
    }
}
