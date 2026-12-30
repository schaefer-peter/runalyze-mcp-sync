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
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Orchestrates metric collection and recommendation generation for the current day and
 * persists the latest valid recommendation.
 *
 * <p>Publication order is based on the generation start instant plus a monotonic per-coach
 * sequence, so an older-started generation that finishes later cannot overwrite a newer
 * result, while manual regeneration at a fixed test clock still replaces the stored result.
 */
@ApplicationScoped
public class TrainingCoach {

    private static final Logger LOG = Logger.getLogger(TrainingCoach.class);

    private final MetricsProvider metricsProvider;
    private final RecommendationGenerator recommendationGenerator;
    private final Clock clock;
    private final ZoneId zoneId;
    private final RecommendationStore recommendationStore;
    private final ScheduleExceptionStore scheduleExceptionStore;
    private final Object publicationLock = new Object();
    private final AtomicLong generationSequence = new AtomicLong();
    private PublicationOrder lastPublishedOrder;

    /**
     * Creates the coach with explicit collaborators.
     *
     * @param metricsProvider         source of training metrics
     * @param recommendationGenerator generates the recommendation
     * @param clock                   logical clock
     * @param zoneId                  configured IANA timezone
     * @param recommendationStore     durable latest-recommendation store
     * @param scheduleExceptionStore durable schedule-exception store
     */
    @Inject
    public TrainingCoach(
            MetricsProvider metricsProvider,
            RecommendationGenerator recommendationGenerator,
            Clock clock,
            ZoneId zoneId,
            RecommendationStore recommendationStore,
            ScheduleExceptionStore scheduleExceptionStore) {
        this.metricsProvider = metricsProvider;
        this.recommendationGenerator = recommendationGenerator;
        this.clock = clock;
        this.zoneId = zoneId;
        this.recommendationStore = recommendationStore;
        this.scheduleExceptionStore = scheduleExceptionStore;
    }

    /**
     * Loads today's metrics, derives a daily training recommendation and persists it as the
     * latest valid recommendation.
     *
     * @return the generated recommendation
     */
    public TrainingRecommendation generateDailyRecommendation() {
        Instant startedAt = clock.instant();
        long sequence = generationSequence.incrementAndGet();
        LocalDate today = startedAt.atZone(zoneId).toLocalDate();
        TrainingMetrics metrics = metricsProvider.loadMetrics(today);
        List<ScheduleExceptionEntry> scheduleExceptions = scheduleExceptionStore.loadAll();
        TrainingRecommendation generated =
                recommendationGenerator.recommend(metrics, scheduleExceptions);
        TrainingRecommendation candidate = withGeneratedAt(generated, startedAt);
        persistIfNewest(candidate, new PublicationOrder(candidate.date(), startedAt, sequence));
        LOG.infof("Daily recommendation for %s: readiness=%s, score=%d, restDay=%s, primarySession=%s",
                candidate.date(),
                candidate.readiness(),
                candidate.readinessScore(),
                candidate.restDay(),
                candidate.primarySession() == null
                        ? "none"
                        : candidate.primarySession().sport());
        return candidate;
    }

    /**
     * Returns the latest durably stored recommendation, if any.
     *
     * @return latest valid recommendation
     */
    public Optional<TrainingRecommendation> latestRecommendation() {
        return recommendationStore.loadLatest();
    }

    private void persistIfNewest(TrainingRecommendation candidate, PublicationOrder order) {
        synchronized (publicationLock) {
            Optional<TrainingRecommendation> latest = recommendationStore.loadLatest();
            if (latest.isPresent() && !shouldPublish(candidate, order, latest.get())) {
                TrainingRecommendation newer = latest.get();
                LOG.infof("Keeping newer stored recommendation (date=%s, generatedAt=%s); "
                                + "discarding older result (date=%s, generatedAt=%s)",
                        newer.date(), newer.generatedAt(), candidate.date(), candidate.generatedAt());
                return;
            }
            recommendationStore.save(candidate);
            lastPublishedOrder = order;
        }
    }

    private boolean shouldPublish(
            TrainingRecommendation candidate,
            PublicationOrder order,
            TrainingRecommendation existing) {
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
        int timestampComparison = candidate.generatedAt().compareTo(existing.generatedAt());
        if (timestampComparison != 0) {
            return timestampComparison > 0;
        }
        if (lastPublishedOrder != null && lastPublishedOrder.matches(existing)) {
            return order.sequence() > lastPublishedOrder.sequence();
        }
        return true;
    }

    private TrainingRecommendation withGeneratedAt(
            TrainingRecommendation recommendation, Instant generatedAt) {
        return new TrainingRecommendation(
                recommendation.date(),
                recommendation.readiness(),
                recommendation.readinessScore(),
                recommendation.readinessSource(),
                recommendation.restDay(),
                recommendation.summary(),
                recommendation.rationale(),
                recommendation.components(),
                recommendation.trends(),
                recommendation.missingMetrics(),
                recommendation.primarySession(),
                recommendation.omittedSession(),
                recommendation.scheduleDeviation(),
                recommendation.optionalSessions(),
                generatedAt,
                recommendation.activeHealthIssues());
    }

    private record PublicationOrder(LocalDate date, Instant generatedAt, long sequence) {

        boolean matches(TrainingRecommendation recommendation) {
            return Objects.equals(date, recommendation.date())
                    && Objects.equals(generatedAt, recommendation.generatedAt());
        }
    }
}
