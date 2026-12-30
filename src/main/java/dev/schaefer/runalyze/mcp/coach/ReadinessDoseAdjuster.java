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
import dev.schaefer.runalyze.mcp.domain.YogaDose;
import dev.schaefer.runalyze.mcp.domain.YogaFocus;

import java.util.List;
import java.util.Locale;

/**
 * Applies discrete, sport-specific readiness-driven dose adjustments to a baseline session.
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
     * @return adjusted session with baseline dose and structured adjustment reasons
     */
    static SessionSuggestion adjust(SessionSuggestion baseline, ReadinessLevel readiness) {
        return switch (readiness) {
            case LOW -> reduced(baseline, AdjustmentReasonCode.LOW_READINESS_REDUCED_DOSE, "Low readiness");
            case UNKNOWN -> reduced(baseline, AdjustmentReasonCode.UNKNOWN_READINESS_CONSERVATIVE_DOSE,
                    "Unknown readiness: conservative");
            case MODERATE, HIGH -> baseline;
        };
    }

    /**
     * Returns an omission record for a configured session omitted due to low readiness.
     *
     * @param baseline unadjusted baseline session
     * @return omission transparency record with baseline dose and structured reason
     */
    static SessionOmission omitForLowReadiness(SessionSuggestion baseline) {
        SessionDose baselineDose = baseline.baselineDose();
        String explanation = String.format(Locale.ROOT,
                "Low readiness: omitted the %s session (baseline dose: %s).",
                baseline.sport().name(), describe(baselineDose));
        AdjustmentReason reason = new AdjustmentReason(
                AdjustmentReasonCode.LOW_READINESS_OMITTED_SESSION, explanation);
        return new SessionOmission(baseline.sport(), baselineDose, List.of(reason));
    }

    private static SessionSuggestion reduced(
            SessionSuggestion baseline, AdjustmentReasonCode code, String prefix) {
        SessionDose baselineDose = baseline.baselineDose();
        SessionDose adjustedDose = conservativeVariant(baselineDose);
        if (adjustedDose.equals(baselineDose)) {
            return baseline;
        }
        String explanation = String.format(Locale.ROOT,
                "%s: reduced %s dose from (%s) to (%s).",
                prefix, baseline.sport().name(), describe(baselineDose), describe(adjustedDose));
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

    private static String describe(SessionDose dose) {
        return switch (dose) {
            case RunningDose running -> String.format(Locale.ROOT,
                    "%d min %s %s",
                    running.durationMinutes(), running.intensity(), running.workoutType());
            case KettlebellDose kettlebell -> String.format(Locale.ROOT,
                    "%d min %s %d rounds of %d s",
                    kettlebell.durationMinutes(), kettlebell.intensity(),
                    kettlebell.rounds(), kettlebell.workSecondsPerRound());
            case BodyweightDose bodyweight -> String.format(Locale.ROOT,
                    "%d min %s %d sets of %d reps",
                    bodyweight.durationMinutes(), bodyweight.intensity(),
                    bodyweight.sets(), bodyweight.repsPerSet());
            case YogaDose yoga -> String.format(Locale.ROOT,
                    "%d min %s %s",
                    yoga.durationMinutes(), yoga.intensity(), yoga.focus());
        };
    }
}
