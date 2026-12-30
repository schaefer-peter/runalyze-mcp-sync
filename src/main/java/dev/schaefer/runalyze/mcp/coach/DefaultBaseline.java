package dev.schaefer.runalyze.mcp.coach;

import dev.schaefer.runalyze.mcp.config.CoachLanguage;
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
 * are not validated training science. Titles, descriptions and the provisional notice are
 * resolved from the message bundles.
 */
public final class DefaultBaseline {

    /** English provisional notice retained for compatibility with the base message bundle. */
    public static final String PROVISIONAL_NOTICE =
            "Built-in provisional default baseline: generic session template, "
                    + "not a validated training methodology.";

    private DefaultBaseline() {
    }

    /**
     * Returns the default baseline session template in the default German language.
     *
     * @param sport configured sport
     * @return structured session suggestion
     */
    public static SessionSuggestion templateFor(Sport sport) {
        return templateFor(sport, new CoachMessages(CoachLanguage.GERMAN));
    }

    /**
     * Returns the localized built-in provisional baseline session template for the given sport.
     *
     * @param sport    configured sport
     * @param messages message resolver
     * @return structured session suggestion
     */
    public static SessionSuggestion templateFor(Sport sport, CoachMessages messages) {
        Objects.requireNonNull(sport, "sport must not be null");
        Objects.requireNonNull(messages, "messages must not be null");
        String prefix = "session." + sport.name() + ".";
        String title = messages.text(prefix + "title");
        String description = messages.text(prefix + "description");
        return switch (sport) {
            case RUNNING -> unchanged(Sport.RUNNING, title, description,
                    new RunningDose(45, Intensity.EASY, RunningWorkoutType.AEROBIC_BASE));
            case KETTLEBELL -> unchanged(Sport.KETTLEBELL, title, description,
                    new KettlebellDose(25, Intensity.MODERATE, 4, 240));
            case BODYWEIGHT -> unchanged(Sport.BODYWEIGHT, title, description,
                    new BodyweightDose(15, Intensity.EASY, 3, 10));
            case YOGA -> unchanged(Sport.YOGA, title, description,
                    new YogaDose(25, Intensity.RECOVERY, YogaFocus.MOBILITY));
        };
    }

    /**
     * Returns the localized provisional notice attached to baseline recommendations.
     *
     * @param messages message resolver
     * @return provisional notice
     */
    public static String provisionalNotice(CoachMessages messages) {
        Objects.requireNonNull(messages, "messages must not be null");
        return messages.text("rationale.provisional");
    }

    private static SessionSuggestion unchanged(
            Sport sport, String title, String description, SessionDose dose) {
        return new SessionSuggestion(sport, title, description, dose, dose, List.of());
    }
}
