package dev.schaefer.runalyze.mcp.domain;

/**
 * Structured dose for a yoga session.
 *
 * @param durationMinutes planned duration in minutes
 * @param intensity       intended intensity
 * @param focus           primary focus of the yoga practice
 */
public record YogaDose(
        int durationMinutes,
        Intensity intensity,
        YogaFocus focus) implements SessionDose {
}
