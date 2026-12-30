package dev.schaefer.runalyze.mcp.coach;

import dev.schaefer.runalyze.mcp.domain.ScheduleExceptionEntry;
import dev.schaefer.runalyze.mcp.domain.TrainingMetrics;
import dev.schaefer.runalyze.mcp.domain.TrainingRecommendation;
import dev.schaefer.runalyze.mcp.storage.RecommendationStore;
import dev.schaefer.runalyze.mcp.storage.ScheduleExceptionStore;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.jboss.logging.Logger;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

/**
 * Orchestrates metric collection and recommendation generation for the current day and
 * persists the latest valid recommendation.
 */
@ApplicationScoped
public class TrainingCoach {

    private static final Logger LOG = Logger.getLogger(TrainingCoach.class);

    private final MetricsProvider metricsProvider;
    private final RecommendationGenerator recommendationGenerator;
    private final Clock clock;
    private final ZoneId zoneId;
    private final RecommendationStore recommendationStore;
    private final Object publicationLock = new Object();

    @Inject
    ScheduleExceptionStore scheduleExceptionStore;

    /**
     * Creates the coach with explicit collaborators.
     *
     * @param metricsProvider        source of training metrics
     * @param recommendationGenerator generates the recommendation
     * @param clock                  logical clock
     * @param zoneId                 configured IANA timezone
     * @param recommendationStore    durable latest-recommendation store
     */
    @Inject
    public TrainingCoach(
            MetricsProvider metricsProvider,
            RecommendationGenerator recommendationGenerator,
            Clock clock,
            ZoneId zoneId,
            RecommendationStore recommendationStore) {
        this.metricsProvider = metricsProvider;
        this.recommendationGenerator = recommendationGenerator;
        this.clock = clock;
        this.zoneId = zoneId;
        this.recommendationStore = recommendationStore;
    }

    /**
     * Loads today's metrics, derives a daily training recommendation and persists it as the
     * latest valid recommendation.
     *
     * @return the generated recommendation
     */
    public TrainingRecommendation generateDailyRecommendation() {
        LocalDate today = clock.instant().atZone(zoneId).toLocalDate();
        TrainingMetrics metrics = metricsProvider.loadMetrics(today);
        List<ScheduleExceptionEntry> scheduleExceptions = scheduleExceptionStore.loadAll();
        TrainingRecommendation recommendation =
                recommendationGenerator.recommend(metrics, scheduleExceptions);
        persistIfNewest(recommendation);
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

    /**
     * Returns the latest durably stored recommendation, if any.
     *
     * @return latest valid recommendation
     */
    public Optional<TrainingRecommendation> latestRecommendation() {
        return recommendationStore.loadLatest();
    }

    private void persistIfNewest(TrainingRecommendation candidate) {
        synchronized (publicationLock) {
            Optional<TrainingRecommendation> latest = recommendationStore.loadLatest();
            if (latest.isPresent() && !isNotOlder(candidate, latest.get())) {
                TrainingRecommendation newer = latest.get();
                LOG.infof("Keeping newer stored recommendation (date=%s, generatedAt=%s); "
                                + "discarding older result (date=%s, generatedAt=%s)",
                        newer.date(), newer.generatedAt(), candidate.date(), candidate.generatedAt());
                return;
            }
            recommendationStore.save(candidate);
        }
    }

    private static boolean isNotOlder(
            TrainingRecommendation candidate, TrainingRecommendation existing) {
        if (candidate.date() == null) {
            return false;
        }
        if (existing.date() == null) {
            return true;
        }
        int dateComparison = candidate.date().compareTo(existing.date());
        if (dateComparison != 0) {
            return dateComparison > 0;
        }
        if (existing.generatedAt() == null) {
            return true;
        }
        if (candidate.generatedAt() == null) {
            return false;
        }
        return !candidate.generatedAt().isBefore(existing.generatedAt());
    }
}
