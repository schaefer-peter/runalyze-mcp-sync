package dev.schaefer.runalyze.mcp.coach;

import dev.schaefer.runalyze.mcp.domain.BodyweightDose;
import dev.schaefer.runalyze.mcp.domain.Intensity;
import dev.schaefer.runalyze.mcp.domain.KettlebellDose;
import dev.schaefer.runalyze.mcp.domain.RunningDose;
import dev.schaefer.runalyze.mcp.domain.RunningWorkoutType;
import dev.schaefer.runalyze.mcp.domain.SessionDose;
import dev.schaefer.runalyze.mcp.domain.SessionSuggestion;
import dev.schaefer.runalyze.mcp.domain.Sport;
import dev.schaefer.runalyze.mcp.domain.YogaDose;
import dev.schaefer.runalyze.mcp.domain.YogaFocus;

import java.util.List;
import java.util.Objects;

/**
 * Built-in default baseline with one provisional structured session template per sport.
 *
 * <p>This is the single implicit standard training method of v1, not a configurable
 * methodology engine. The templates are explicitly provisional coaching heuristics and
 * are not validated training science.
 */
public final class DefaultBaseline {

    /** Provisional notice attached to generated recommendations using the default baseline. */
    public static final String PROVISIONAL_NOTICE =
            "Built-in provisional default baseline: generic session template, "
                    + "not a validated training methodology.";

    private DefaultBaseline() {
    }

    /**
     * Returns the built-in provisional baseline session template for the given sport.
     *
     * @param sport configured sport
     * @return structured session suggestion
     */
    public static SessionSuggestion templateFor(Sport sport) {
        Objects.requireNonNull(sport, "sport must not be null");
        return switch (sport) {
            case RUNNING -> unchanged(Sport.RUNNING, "Aerobic base run",
                    "Steady zone 2 run at a conversational pace.",
                    new RunningDose(45, Intensity.EASY, RunningWorkoutType.AEROBIC_BASE));
            case KETTLEBELL -> unchanged(Sport.KETTLEBELL, "Kettlebell strength circuit",
                    "Swings, goblet squats, presses and carries at RPE 6-7.",
                    new KettlebellDose(25, Intensity.MODERATE, 4, 240));
            case BODYWEIGHT -> unchanged(Sport.BODYWEIGHT, "Bodyweight core and mobility",
                    "Core stability, glute activation and a short mobility routine.",
                    new BodyweightDose(15, Intensity.EASY, 3, 10));
            case YOGA -> unchanged(Sport.YOGA, "Restorative yoga and mobility",
                    "Gentle yoga flow, hip openers and breathing exercises to support recovery.",
                    new YogaDose(25, Intensity.RECOVERY, YogaFocus.MOBILITY));
        };
    }

    private static SessionSuggestion unchanged(
            Sport sport, String title, String description, SessionDose dose) {
        return new SessionSuggestion(sport, title, description, dose, dose, List.of());
    }
}
