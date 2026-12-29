package dev.schaefer.runalyze.mcp.mcp;

import dev.schaefer.runalyze.mcp.coach.MetricsProvider;
import dev.schaefer.runalyze.mcp.domain.ActivitySummary;
import dev.schaefer.runalyze.mcp.domain.HrvMetrics;
import dev.schaefer.runalyze.mcp.domain.SleepMetrics;
import dev.schaefer.runalyze.mcp.domain.TrainingLoadMetrics;
import dev.schaefer.runalyze.mcp.domain.TrainingMetrics;
import jakarta.enterprise.context.ApplicationScoped;
import org.jboss.logging.Logger;

import java.time.LocalDate;

/**
 * Runalyze-backed implementation of {@link MetricsProvider}.
 *
 * <p>This class is the integration point between the MCP layer and the coach. The placeholder
 * currently returns an empty metrics snapshot. The next implementation step is to call the
 * Runalyze MCP tools through {@link McpClient} and map their responses to {@link SleepMetrics},
 * {@link HrvMetrics}, {@link TrainingLoadMetrics} and {@link ActivitySummary}.
 */
@ApplicationScoped
public class RunalyzeMetricsProvider implements MetricsProvider {

    private static final Logger LOG = Logger.getLogger(RunalyzeMetricsProvider.class);

    @Override
    public TrainingMetrics loadMetrics(LocalDate date) {
        // TODO: Fetch sleep, HRV, training load and recent activities via the Runalyze MCP tools.
        LOG.debugf("Runalyze MCP metric mapping is not implemented yet; returning placeholder metrics for %s", date);
        return TrainingMetrics.empty(date);
    }
}
