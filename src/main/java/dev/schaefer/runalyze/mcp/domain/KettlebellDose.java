package dev.schaefer.runalyze.mcp.domain;

/**
 * Structured dose for a kettlebell session.
 *
 * @param durationMinutes     planned duration in minutes
 * @param intensity           intended intensity
 * @param rounds              number of circuit rounds
 * @param workSecondsPerRound work time per round in seconds
 */
public record KettlebellDose(
        int durationMinutes,
        Intensity intensity,
        int rounds,
        int workSecondsPerRound) implements SessionDose {
}
