package dev.schaefer.runalyze.mcp.storage;

import dev.schaefer.runalyze.mcp.domain.TrainingRecommendation;

import java.util.Optional;

/**
 * Durable storage boundary for the latest valid recommendation.
 */
public interface RecommendationStore {

    /**
     * Loads the latest stored recommendation, if one exists.
     *
     * @return latest valid recommendation
     */
    Optional<TrainingRecommendation> loadLatest();

    /**
     * Replaces the stored latest recommendation.
     *
     * @param recommendation valid recommendation to persist
     */
    void save(TrainingRecommendation recommendation);
}
