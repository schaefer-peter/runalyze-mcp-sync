package dev.schaefer.runalyze.mcp.coach;

import dev.schaefer.runalyze.mcp.domain.TrainingMetrics;
import dev.schaefer.runalyze.mcp.domain.TrainingRecommendation;

/**
 * Derives a daily training recommendation from a metrics snapshot.
 */
@FunctionalInterface
public interface RecommendationGenerator {

    /**
     * Generates a recommendation for the date stored in the metrics snapshot.
     *
     * @param metrics metrics snapshot, must not be {@code null}
     * @return daily training recommendation
     */
    TrainingRecommendation recommend(TrainingMetrics metrics);
}
