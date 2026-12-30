package dev.schaefer.runalyze.mcp.coach;

import dev.schaefer.runalyze.mcp.domain.AdjustmentReason;
import dev.schaefer.runalyze.mcp.domain.AdjustmentReasonCode;
import dev.schaefer.runalyze.mcp.domain.BodyweightDose;
import dev.schaefer.runalyze.mcp.domain.Intensity;
import dev.schaefer.runalyze.mcp.domain.KettlebellDose;
import dev.schaefer.runalyze.mcp.domain.ReadinessLevel;
import dev.schaefer.runalyze.mcp.domain.RunningDose;
import dev.schaefer.runalyze.mcp.domain.RunningWorkoutType;
import dev.schaefer.runalyze.mcp.domain.SessionDose;
import dev.schaefer.runalyze.mcp.domain.SessionOmission;
import dev.schaefer.runalyze.mcp.domain.SessionSuggestion;
import dev.schaefer.runalyze.mcp.domain.Sport;
import dev.schaefer.runalyze.mcp.domain.YogaDose;
import dev.schaefer.runalyze.mcp.domain.YogaFocus;

import java.util.List;
import java.util.Objects;

/**
 * Applies discrete, sport-specific readiness-driven dose adjustments to a baseline session.
 *
 * <p>Adjustment explanations and display labels are resolved from the message bundles.
 */
final class ReadinessDoseAdjuster {

    private ReadinessDoseAdjuster() {
    }

    /**
     * Returns the dose-adjusted variant of a baseline session for the readiness level.
     *
     * <p>Moderate and high readiness keep the baseline dose unchanged. Low readiness applies a
     * discrete reduced variant, and unknown readiness applies the conservative reduced variant.
     * Readiness never increases any dose parameter above the baseline.
     *
     * @param baseline  unadjusted baseline session
     * @param readiness discrete readiness level
     * @param messages  message resolver
     * @return adjusted session with baseline dose and structured adjustment reasons
     */
    static SessionSuggestion adjust(
            SessionSuggestion baseline, ReadinessLevel readiness, CoachMessages messages) {
        Objects.requireNonNull(messages, "messages must not be null");
        return switch (readiness) {
            case LOW -> reduced(
                    baseline, AdjustmentReasonCode.LOW_READINESS_REDUCED_DOSE, messages);
            case UNKNOWN -> reduced(
                    baseline, AdjustmentReasonCode.UNKNOWN_READINESS_CONSERVATIVE_DOSE, messages);
            case MODERATE, HIGH -> baseline;
        };
    }

    /**
     * Returns an omission record for a configured session omitted due to low readiness.
     *
     * @param baseline unadjusted baseline session
     * @param messages message resolver
     * @return omission transparency record with baseline dose and structured reason
     */
    static SessionOmission omitForLowReadiness(
            SessionSuggestion baseline, CoachMessages messages) {
        Objects.requireNonNull(messages, "messages must not be null");
        SessionDose baselineDose = baseline.baselineDose();
        AdjustmentReasonCode code = AdjustmentReasonCode.LOW_READINESS_OMITTED_SESSION;
        String explanation = messages.format(
                "adjustment.omitted." + code.name(),
                sportLabel(baseline.sport(), messages),
                describe(baselineDose, messages));
        AdjustmentReason reason = new AdjustmentReason(code, explanation);
        return new SessionOmission(baseline.sport(), baselineDose, List.of(reason));
    }

    private static SessionSuggestion reduced(
            SessionSuggestion baseline, AdjustmentReasonCode code, CoachMessages messages) {
        SessionDose baselineDose = baseline.baselineDose();
        SessionDose adjustedDose = conservativeVariant(baselineDose);
        if (adjustedDose.equals(baselineDose)) {
            return baseline;
        }
        String explanation = messages.format(
                "adjustment.reduced." + code.name(),
                sportLabel(baseline.sport(), messages),
                describe(baselineDose, messages),
                describe(adjustedDose, messages));
        AdjustmentReason reason = new AdjustmentReason(code, explanation);
        return new SessionSuggestion(
                baseline.sport(),
                baseline.title(),
                baseline.description(),
                adjustedDose,
                baselineDose,
                List.of(reason));
    }

    private static SessionDose conservativeVariant(SessionDose baselineDose) {
        return switch (baselineDose) {
            case RunningDose dose -> new RunningDose(
                    Math.min(dose.durationMinutes(), 25),
                    lowerIntensity(dose.intensity(), Intensity.RECOVERY),
                    RunningWorkoutType.RECOVERY);
            case KettlebellDose dose -> new KettlebellDose(
                    Math.min(dose.durationMinutes(), 15),
                    lowerIntensity(dose.intensity(), Intensity.EASY),
                    Math.min(dose.rounds(), 2),
                    Math.min(dose.workSecondsPerRound(), 180));
            case BodyweightDose dose -> new BodyweightDose(
                    Math.min(dose.durationMinutes(), 10),
                    lowerIntensity(dose.intensity(), Intensity.RECOVERY),
                    Math.min(dose.sets(), 2),
                    Math.min(dose.repsPerSet(), 8));
            case YogaDose dose -> new YogaDose(
                    Math.min(dose.durationMinutes(), 15),
                    lowerIntensity(dose.intensity(), Intensity.RECOVERY),
                    YogaFocus.RECOVERY);
        };
    }

    private static Intensity lowerIntensity(Intensity baseline, Intensity maximum) {
        return baseline.ordinal() <= maximum.ordinal() ? baseline : maximum;
    }

    private static String sportLabel(Sport sport, CoachMessages messages) {
        return messages.text("sport." + sport.name());
    }

    private static String describe(SessionDose dose, CoachMessages messages) {
        return switch (dose) {
            case RunningDose running -> messages.format(
                    "dose.RUNNING",
                    running.durationMinutes(),
                    intensityLabel(running.intensity(), messages),
                    workoutTypeLabel(running.workoutType(), messages));
            case KettlebellDose kettlebell -> messages.format(
                    "dose.KETTLEBELL",
                    kettlebell.durationMinutes(),
                    intensityLabel(kettlebell.intensity(), messages),
                    kettlebell.rounds(),
                    kettlebell.workSecondsPerRound());
            case BodyweightDose bodyweight -> messages.format(
                    "dose.BODYWEIGHT",
                    bodyweight.durationMinutes(),
                    intensityLabel(bodyweight.intensity(), messages),
                    bodyweight.sets(),
                    bodyweight.repsPerSet());
            case YogaDose yoga -> messages.format(
                    "dose.YOGA",
                    yoga.durationMinutes(),
                    intensityLabel(yoga.intensity(), messages),
                    yogaFocusLabel(yoga.focus(), messages));
        };
    }

    private static String intensityLabel(Intensity intensity, CoachMessages messages) {
        return messages.text("intensity." + intensity.name());
    }

    private static String workoutTypeLabel(RunningWorkoutType workoutType, CoachMessages messages) {
        return messages.text("workoutType." + workoutType.name());
    }

    private static String yogaFocusLabel(YogaFocus focus, CoachMessages messages) {
        return messages.text("yogaFocus." + focus.name());
    }
}
