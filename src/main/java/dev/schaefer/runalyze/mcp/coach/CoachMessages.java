package dev.schaefer.runalyze.mcp.coach;

import dev.schaefer.runalyze.mcp.config.CoachLanguage;
import dev.schaefer.runalyze.mcp.domain.AdjustmentReasonCode;
import dev.schaefer.runalyze.mcp.domain.BodyweightDose;
import dev.schaefer.runalyze.mcp.domain.Intensity;
import dev.schaefer.runalyze.mcp.domain.KettlebellDose;
import dev.schaefer.runalyze.mcp.domain.MetricGroup;
import dev.schaefer.runalyze.mcp.domain.ReadinessLevel;
import dev.schaefer.runalyze.mcp.domain.RunningDose;
import dev.schaefer.runalyze.mcp.domain.RunningWorkoutType;
import dev.schaefer.runalyze.mcp.domain.ScheduleDeviation;
import dev.schaefer.runalyze.mcp.domain.ScheduleExceptionOutcome;
import dev.schaefer.runalyze.mcp.domain.SessionDose;
import dev.schaefer.runalyze.mcp.domain.SessionOmission;
import dev.schaefer.runalyze.mcp.domain.SessionSuggestion;
import dev.schaefer.runalyze.mcp.domain.Sport;
import dev.schaefer.runalyze.mcp.domain.YogaDose;
import dev.schaefer.runalyze.mcp.domain.YogaFocus;

import java.time.DayOfWeek;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.ResourceBundle;

/**
 * Resolves user-facing recommendation text from the German/English message bundles.
 *
 * <p>The base bundle is English and therefore also acts as the fallback for any key that
 * is missing from the selected language. Messages are formatted with invariant numeric
 * formatting so decimal separators stay stable across deployments.
 */
public final class CoachMessages {

    private static final String BUNDLE_NAME = "messages.messages";

    private final ResourceBundle bundle;

    /**
     * Creates a message resolver for a supported coach language.
     *
     * @param language configured coach language, must not be {@code null}
     */
    public CoachMessages(CoachLanguage language) {
        this(Objects.requireNonNull(language, "language must not be null").locale());
    }

    /**
     * Creates a message resolver for a locale, falling back to the English base bundle.
     *
     * @param locale locale used for bundle lookup, must not be {@code null}
     */
    public CoachMessages(Locale locale) {
        Objects.requireNonNull(locale, "locale must not be null");
        this.bundle = ResourceBundle.getBundle(
                BUNDLE_NAME,
                locale,
                ResourceBundle.Control.getNoFallbackControl(ResourceBundle.Control.FORMAT_PROPERTIES));
    }

    /**
     * Returns the resolved message template for the given key.
     *
     * @param key message key
     * @return message template or text
     */
    public String text(String key) {
        return bundle.getString(key);
    }

    /**
     * Resolves and formats a message with the given arguments.
     *
     * @param key       message key
     * @param arguments format arguments
     * @return formatted message
     */
    public String format(String key, Object... arguments) {
        return String.format(Locale.ROOT, bundle.getString(key), arguments);
    }

    /**
     * Returns the localized display label for a sport.
     *
     * @param sport sport
     * @return localized sport label
     */
    public String sportLabel(Sport sport) {
        return text("sport." + Objects.requireNonNull(sport, "sport must not be null").name());
    }

    /**
     * Returns the localized display label for a weekday.
     *
     * @param day weekday
     * @return localized weekday label
     */
    public String dayLabel(DayOfWeek day) {
        return text("day." + Objects.requireNonNull(day, "day must not be null").name());
    }

    /**
     * Returns the localized display label for a metric group.
     *
     * @param group metric group
     * @return localized metric group label
     */
    public String metricGroupLabel(MetricGroup group) {
        return text("metricGroup." + Objects.requireNonNull(group, "group must not be null").name());
    }

    /**
     * Formats a comma-separated list of localized metric group labels.
     *
     * @param missing missing metric groups
     * @return formatted labels
     */
    public String metricGroupLabels(List<MetricGroup> missing) {
        return missing.stream()
                .map(this::metricGroupLabel)
                .reduce((left, right) -> left + ", " + right)
                .orElse("");
    }

    /**
     * Returns the localized display label for an intensity.
     *
     * @param intensity intensity
     * @return localized intensity label
     */
    public String intensityLabel(Intensity intensity) {
        return text("intensity." + Objects.requireNonNull(intensity, "intensity must not be null").name());
    }

    /**
     * Returns the localized display label for a running workout type.
     *
     * @param workoutType running workout type
     * @return localized workout type label
     */
    public String workoutTypeLabel(RunningWorkoutType workoutType) {
        return text("workoutType."
                + Objects.requireNonNull(workoutType, "workoutType must not be null").name());
    }

    /**
     * Returns the localized display label for a yoga focus.
     *
     * @param focus yoga focus
     * @return localized yoga focus label
     */
    public String yogaFocusLabel(YogaFocus focus) {
        return text("yogaFocus." + Objects.requireNonNull(focus, "focus must not be null").name());
    }

    /**
     * Formats a human-readable display description of a structured session dose.
     *
     * @param dose session dose
     * @return localized dose description
     */
    public String describeDose(SessionDose dose) {
        Objects.requireNonNull(dose, "dose must not be null");
        return switch (dose) {
            case RunningDose running -> format(
                    "dose.RUNNING",
                    running.durationMinutes(),
                    intensityLabel(running.intensity()),
                    workoutTypeLabel(running.workoutType()));
            case KettlebellDose kettlebell -> format(
                    "dose.KETTLEBELL",
                    kettlebell.durationMinutes(),
                    intensityLabel(kettlebell.intensity()),
                    kettlebell.rounds(),
                    kettlebell.workSecondsPerRound());
            case BodyweightDose bodyweight -> format(
                    "dose.BODYWEIGHT",
                    bodyweight.durationMinutes(),
                    intensityLabel(bodyweight.intensity()),
                    bodyweight.sets(),
                    bodyweight.repsPerSet());
            case YogaDose yoga -> format(
                    "dose.YOGA",
                    yoga.durationMinutes(),
                    intensityLabel(yoga.intensity()),
                    yogaFocusLabel(yoga.focus()));
        };
    }

    /**
     * Formats the localized recommendation summary from the plan transparency fields.
     *
     * @param readiness       readiness level
     * @param restDay         whether the date is a configured rest day
     * @param primarySession  primary session, may be {@code null}
     * @param omittedSession  omitted session, may be {@code null}
     * @param deviation       applied schedule exception deviation, may be {@code null}
     * @return localized summary
     */
    public String recommendationSummary(
            ReadinessLevel readiness,
            boolean restDay,
            SessionSuggestion primarySession,
            SessionOmission omittedSession,
            ScheduleDeviation deviation) {
        Objects.requireNonNull(readiness, "readiness must not be null");
        if (restDay) {
            return text("summary.restDay");
        }
        if (omittedSession != null) {
            String sport = sportLabel(omittedSession.sport());
            if (deviation != null) {
                return format("summary.session.omitted.scheduleException", sport);
            }
            boolean unknownOmission = omittedSession.adjustmentReasons().stream()
                    .anyMatch(reason -> reason.code() == AdjustmentReasonCode.UNKNOWN_READINESS_OMITTED_SESSION);
            return format(unknownOmission
                    ? "summary.session.omitted.unknownReadiness"
                    : "summary.session.omitted.lowReadiness", sport);
        }
        if (primarySession == null && deviation != null) {
            if (deviation.outcome() == ScheduleExceptionOutcome.MOVE) {
                return format(
                        "summary.exception.moveSource",
                        sportLabel(deviation.sourceSport()),
                        deviation.targetDate());
            }
            return format("summary.exception.skip", sportLabel(deviation.sourceSport()));
        }
        if (deviation != null && deviation.outcome() == ScheduleExceptionOutcome.SUBSTITUTE) {
            return format(
                    "summary.exception.substitute",
                    sportLabel(deviation.sourceSport()),
                    sportLabel(deviation.effectiveSport()));
        }
        if (deviation != null && deviation.outcome() == ScheduleExceptionOutcome.MOVE) {
            return format(
                    "summary.exception.moveTarget",
                    sportLabel(deviation.sourceSport()),
                    deviation.exceptionDate());
        }
        return text("summary.readiness." + readiness.name());
    }
}
