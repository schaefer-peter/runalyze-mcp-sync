package dev.schaefer.runalyze.mcp.domain;

import java.util.Objects;

/**
 * A single structured training session suggestion for a specific sport.
 *
 * @param sport       recommended sport
 * @param title       short session title
 * @param description actionable session description
 * @param dose        sport-specific structured dose
 */
public record SessionSuggestion(
        Sport sport,
        String title,
        String description,
        SessionDose dose) {

    public SessionSuggestion {
        Objects.requireNonNull(sport, "sport must not be null");
        Objects.requireNonNull(title, "title must not be null");
        Objects.requireNonNull(description, "description must not be null");
        Objects.requireNonNull(dose, "dose must not be null");
    }
}
