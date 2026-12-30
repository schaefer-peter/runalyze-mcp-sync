package dev.schaefer.runalyze.mcp.domain;

/**
 * Structured dose for a running session.
 *
 * @param durationMinutes planned duration in minutes
 * @param intensity       intended intensity
 * @param workoutType     structural focus of the run
 */
public record RunningDose(
        int durationMinutes,
        Intensity intensity,
        RunningWorkoutType workoutType) implements SessionDose {
}
