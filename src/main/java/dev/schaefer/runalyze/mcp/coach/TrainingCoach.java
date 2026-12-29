package dev.schaefer.runalyze.mcp.coach;

import dev.schaefer.runalyze.mcp.domain.TrainingMetrics;
import dev.schaefer.runalyze.mcp.domain.TrainingRecommendation;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.jboss.logging.Logger;

import java.time.LocalDate;

/**
 * Orchestrates metric collection and recommendation generation for the current day.
 */
@ApplicationScoped
public class TrainingCoach {

    private static final Logger LOG = Logger.getLogger(TrainingCoach.class);

    private final MetricsProvider metricsProvider;
    private final RecommendationEngine recommendationEngine;

    @Inject
    public TrainingCoach(MetricsProvider metricsProvider, RecommendationEngine recommendationEngine) {
        this.metricsProvider = metricsProvider;
        this.recommendationEngine = recommendationEngine;
    }

    /**
     * Loads today's metrics and derives a daily training recommendation.
     *
     * @return the generated recommendation
     */
    public TrainingRecommendation generateDailyRecommendation() {
        LocalDate today = LocalDate.now();
        TrainingMetrics metrics = metricsProvider.loadMetrics(today);
        TrainingRecommendation recommendation = recommendationEngine.recommend(metrics);
        LOG.infof("Daily recommendation for %s: readiness=%s, score=%d, sessions=%d",
                recommendation.date(),
                recommendation.readiness(),
                recommendation.readinessScore(),
                recommendation.sessions().size());
        return recommendation;
    }
}
