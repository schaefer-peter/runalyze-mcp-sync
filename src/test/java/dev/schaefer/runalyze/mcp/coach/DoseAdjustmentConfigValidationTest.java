package dev.schaefer.runalyze.mcp.coach;

import dev.schaefer.runalyze.mcp.config.DoseAdjustmentConfig;
import dev.schaefer.runalyze.mcp.config.DoseAdjustmentConfigProducer;
import dev.schaefer.runalyze.mcp.config.LowReadinessAction;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class DoseAdjustmentConfigValidationTest {

    @Test
    void defaultsToReducingTheSessionForLowReadiness() {
        DoseAdjustmentConfig config = DoseAdjustmentConfig.defaults();

        assertEquals(LowReadinessAction.REDUCE, config.lowReadinessAction());
    }

    @Test
    void parsesConfiguredLowReadinessActionCaseInsensitively() {
        assertEquals(LowReadinessAction.OMIT, LowReadinessAction.parse(" OMIT "));

        DoseAdjustmentConfigProducer producer = new DoseAdjustmentConfigProducer("omit");

        assertEquals(LowReadinessAction.OMIT, producer.doseAdjustmentConfig().lowReadinessAction());
    }

    @Test
    void rejectsUnknownLowReadinessAction() {
        assertThrows(IllegalArgumentException.class, () -> LowReadinessAction.parse("scale"));
        assertThrows(IllegalArgumentException.class, () -> LowReadinessAction.parse(""));
        assertThrows(IllegalArgumentException.class, () -> new DoseAdjustmentConfigProducer("scale"));
    }
}
