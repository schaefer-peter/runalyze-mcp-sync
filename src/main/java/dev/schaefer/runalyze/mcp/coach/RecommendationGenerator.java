package dev.schaefer.runalyze.mcp.coach;

import dev.schaefer.runalyze.mcp.domain.ScheduleExceptionEntry;
import dev.schaefer.runalyze.mcp.domain.TrainingMetrics;
import dev.schaefer.runalyze.mcp.domain.TrainingRecommendation;

import java.util.List;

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

    /**
     * Generates a recommendation taking date-specific schedule exceptions into account.
     *
     * <p>Implementations that do not support schedule exceptions fall back to the
     * exception-free recommendation operation.
     *
     * @param metrics            metrics snapshot, must not be {@code null}
     * @param scheduleExceptions stored date-specific schedule exceptions, must not be {@code null}
     * @return daily training recommendation
     */
    default TrainingRecommendation recommend(
            TrainingMetrics metrics, List<ScheduleExceptionEntry> scheduleExceptions) {
        return recommend(metrics);
    }
}
