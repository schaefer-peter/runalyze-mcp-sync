package dev.schaefer.runalyze.mcp.config;

import io.quarkus.runtime.Startup;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import org.eclipse.microprofile.config.inject.ConfigProperty;

/**
 * Binds and validates the readiness-driven dose adjustment configuration during startup.
 *
 * <p>An unknown low-readiness action causes construction to fail, which prevents the
 * application from starting with an invalid configuration.
 */
@Startup
@ApplicationScoped
public class DoseAdjustmentConfigProducer {

    private final DoseAdjustmentConfig config;

    @Inject
    public DoseAdjustmentConfigProducer(
            @ConfigProperty(
                    name = "coach.dose-adjustment.low-readiness-action",
                    defaultValue = DoseAdjustmentConfig.DEFAULT_LOW_READINESS_ACTION)
            String lowReadinessAction) {
        this.config = new DoseAdjustmentConfig(LowReadinessAction.parse(lowReadinessAction));
    }

    /**
     * Exposes the validated dose adjustment configuration.
     *
     * @return dose adjustment configuration
     */
    @Produces
    @Singleton
    public DoseAdjustmentConfig doseAdjustmentConfig() {
        return config;
    }
}
