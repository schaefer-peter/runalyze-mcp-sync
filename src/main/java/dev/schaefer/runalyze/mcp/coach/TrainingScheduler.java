package dev.schaefer.runalyze.mcp.coach;

import dev.schaefer.runalyze.mcp.config.CoachScheduleConfig;
import dev.schaefer.runalyze.mcp.domain.TrainingRecommendation;
import io.quarkus.scheduler.Scheduled;
import io.quarkus.scheduler.Scheduled.ConcurrentExecution;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.jboss.logging.Logger;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;

/**
 * Runs the daily recommendation generation on a configurable cron schedule and retries
 * at configured local times until the configured deadline while required metric groups
 * are missing.
 *
 * <p>Retries only continue for missing required metric groups. Other failures, such as an
 * unavailable MCP integration, are logged and do not trigger further retries. Once the
 * deadline has passed no recommendation is published and the previous stored
 * recommendation remains available unchanged.
 */
@ApplicationScoped
public class TrainingScheduler {

    private static final Logger LOG = Logger.getLogger(TrainingScheduler.class);

    private final TrainingCoach coach;
    private final Clock clock;
    private final ZoneId zoneId;
    private final CoachScheduleConfig schedule;

    private LocalDate pendingRetryDate;
    private Instant lastAttemptAt;

    /**
     * Creates the scheduler with explicit collaborators.
     *
     * @param coach    application operation for daily recommendation generation
     * @param clock    logical clock
     * @param zoneId   configured IANA timezone
     * @param schedule validated schedule and retry configuration
     */
    @Inject
    public TrainingScheduler(
            TrainingCoach coach,
            Clock clock,
            ZoneId zoneId,
            CoachScheduleConfig schedule) {
        this.coach = coach;
        this.clock = clock;
        this.zoneId = zoneId;
        this.schedule = schedule;
    }

    /**
     * Scheduled daily generation entry point.
     */
    @Scheduled(
            identity = "daily-training-recommendation",
            cron = "{coach.schedule.cron}",
            timeZone = "{coach.timezone}",
            concurrentExecution = ConcurrentExecution.SKIP)
    void generateDailyRecommendation() {
        runDailySchedule();
    }

    /**
     * Scheduled retry check entry point.
     */
    @Scheduled(
            identity = "daily-training-recommendation-retry",
            every = "1m",
            timeZone = "{coach.timezone}",
            concurrentExecution = ConcurrentExecution.SKIP)
    void retryDailyRecommendation() {
        processScheduledRetries();
    }

    /**
     * Runs the scheduled daily generation for the current local day.
     *
     * <p>If required metric groups are missing, the day becomes eligible for retries at
     * the configured retry times until the deadline. Any other runtime failure is logged
     * and does not start retries.
     */
    public synchronized void runDailySchedule() {
        Instant now = clock.instant();
        LocalDate today = now.atZone(zoneId).toLocalDate();
        lastAttemptAt = now;
        try {
            TrainingRecommendation recommendation = coach.generateDailyRecommendation();
            pendingRetryDate = null;
            LOG.infof("Scheduled recommendation for %s: %s", today, recommendation.summary());
        } catch (MissingRequiredMetricsException e) {
            pendingRetryDate = today;
            LOG.warnf("Scheduled recommendation for %s is missing required metrics %s; retrying until %s",
                    today, e.missingMetrics(), schedule.deadline());
        } catch (RuntimeException e) {
            pendingRetryDate = null;
            LOG.error("Scheduled daily recommendation failed", e);
        }
    }

    /**
     * Processes a due configured retry for the current local day.
     *
     * <p>Does nothing when no retry is pending, before the next configured retry time, or
     * after the deadline. Reaching the deadline without complete required data clears the
     * pending retry and leaves the stored recommendation untouched.
     */
    public synchronized void processScheduledRetries() {
        if (pendingRetryDate == null) {
            return;
        }
        Instant now = clock.instant();
        ZonedDateTime localNow = now.atZone(zoneId);
        LocalDate today = localNow.toLocalDate();
        if (!pendingRetryDate.equals(today)) {
            LOG.warnf("Scheduled recommendation for %s was not published before deadline %s",
                    pendingRetryDate, schedule.deadline());
            pendingRetryDate = null;
            return;
        }
        if (localNow.toLocalTime().isAfter(schedule.deadline())) {
            LOG.warnf("Scheduled recommendation for %s not published: deadline %s passed with missing required metrics",
                    today, schedule.deadline());
            pendingRetryDate = null;
            return;
        }
        if (!hasDueRetry(today, now)) {
            return;
        }
        lastAttemptAt = now;
        try {
            TrainingRecommendation recommendation = coach.generateDailyRecommendation();
            pendingRetryDate = null;
            LOG.infof("Scheduled recommendation retried for %s: %s", today, recommendation.summary());
        } catch (MissingRequiredMetricsException e) {
            LOG.warnf("Scheduled retry for %s still missing required metrics %s", today, e.missingMetrics());
        } catch (RuntimeException e) {
            pendingRetryDate = null;
            LOG.errorf(e, "Scheduled retry failed for %s; stopping retries because required metrics "
                    + "were not the only failure", today);
        }
    }

    private boolean hasDueRetry(LocalDate date, Instant now) {
        for (LocalTime retryTime : schedule.retryTimes()) {
            Instant retryInstant = date.atTime(retryTime).atZone(zoneId).toInstant();
            if (!retryInstant.isAfter(now)
                    && (lastAttemptAt == null || retryInstant.isAfter(lastAttemptAt))) {
                return true;
            }
        }
        return false;
    }
}
