package dev.schaefer.runalyze.mcp.coach;

import dev.schaefer.runalyze.mcp.domain.TrainingMetrics;
import dev.schaefer.runalyze.mcp.domain.TrainingRecommendation;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.jboss.logging.Logger;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;

/**
 * Orchestrates metric collection and recommendation generation for the current day.
 */
@ApplicationScoped
public class TrainingCoach {

    private static final Logger LOG = Logger.getLogger(TrainingCoach.class);
    private static final ZoneId DEFAULT_ZONE = ZoneId.of("Europe/Berlin");

    private final MetricsProvider metricsProvider;
    private final RecommendationGenerator recommendationGenerator;
    private final Clock clock;
    private final ZoneId zoneId;

    /**
     * Creates a coach with the default timezone and system clock.
     *
     * @param metricsProvider       source of training metrics
     * @param recommendationGenerator generates the recommendation
     */
    public TrainingCoach(
            MetricsProvider metricsProvider, RecommendationGenerator recommendationGenerator) {
        this(metricsProvider, recommendationGenerator, Clock.system(DEFAULT_ZONE), DEFAULT_ZONE);
    }

    @Inject
    public TrainingCoach(
            MetricsProvider metricsProvider,
            RecommendationGenerator recommendationGenerator,
            Clock clock,
            ZoneId zoneId) {
        this.metricsProvider = metricsProvider;
        this.recommendationGenerator = recommendationGenerator;
        this.clock = clock;
        this.zoneId = zoneId;
    }

    /**
     * Loads today's metrics and derives a daily training recommendation.
     *
     * @return the generated recommendation
     */
    public TrainingRecommendation generateDailyRecommendation() {
        LocalDate today = clock.instant().atZone(zoneId).toLocalDate();
        TrainingMetrics metrics = metricsProvider.loadMetrics(today);
        TrainingRecommendation recommendation = recommendationGenerator.recommend(metrics);
        LOG.infof("Daily recommendation for %s: readiness=%s, score=%d, restDay=%s, primarySession=%s",
                recommendation.date(),
                recommendation.readiness(),
                recommendation.readinessScore(),
                recommendation.restDay(),
                recommendation.primarySession() == null
                        ? "none"
                        : recommendation.primarySession().sport());
        return recommendation;
    }
}
