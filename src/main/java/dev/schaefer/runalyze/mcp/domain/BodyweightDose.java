package dev.schaefer.runalyze.mcp.domain;

/**
 * Structured dose for a bodyweight session.
 *
 * @param durationMinutes planned duration in minutes
 * @param intensity       intended intensity
 * @param sets            number of sets
 * @param repsPerSet      repetitions per set
 */
public record BodyweightDose(
        int durationMinutes,
        Intensity intensity,
        int sets,
        int repsPerSet) implements SessionDose {
}
