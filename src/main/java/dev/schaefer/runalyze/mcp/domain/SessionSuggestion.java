package dev.schaefer.runalyze.mcp.domain;

/**
 * A single training suggestion for a specific sport.
 *
 * @param sport           recommended sport
 * @param intensity       intended intensity
 * @param title           short session title
 * @param description     actionable session description
 * @param durationMinutes planned duration in minutes
 */
public record SessionSuggestion(
        Sport sport,
        Intensity intensity,
        String title,
        String description,
        int durationMinutes) {
}
