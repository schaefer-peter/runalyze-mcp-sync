package dev.schaefer.runalyze.mcp.domain;

/**
 * Assessment of one readiness component included in the app formula.
 *
 * @param component        component type
 * @param score            component score between 0 and 100
 * @param configuredWeight weight configured for this component
 * @param effectiveWeight  weight after renormalising over available components
 * @param assessment       human-readable explanation of the component assessment
 */
public record ReadinessComponent(
        ReadinessComponentType component,
        double score,
        double configuredWeight,
        double effectiveWeight,
        String assessment) {
}
