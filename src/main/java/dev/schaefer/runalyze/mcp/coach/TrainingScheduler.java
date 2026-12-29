package dev.schaefer.runalyze.mcp.coach;

import dev.schaefer.runalyze.mcp.domain.TrainingRecommendation;
import io.quarkus.scheduler.Scheduled;
import io.quarkus.scheduler.Scheduled.ConcurrentExecution;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.jboss.logging.Logger;

/**
 * Triggers the daily recommendation on a configurable cron schedule.
 */
@ApplicationScoped
public class TrainingScheduler {

    private static final Logger LOG = Logger.getLogger(TrainingScheduler.class);

    private final TrainingCoach coach;

    @Inject
    public TrainingScheduler(TrainingCoach coach) {
        this.coach = coach;
    }

    @Scheduled(
            identity = "daily-training-recommendation",
            cron = "{coach.schedule.cron}",
            concurrentExecution = ConcurrentExecution.SKIP)
    void generateDailyRecommendation() {
        try {
            TrainingRecommendation recommendation = coach.generateDailyRecommendation();
            LOG.infof("Scheduled recommendation: %s", recommendation.summary());
        } catch (RuntimeException e) {
            LOG.error("Scheduled daily recommendation failed", e);
        }
    }
}
