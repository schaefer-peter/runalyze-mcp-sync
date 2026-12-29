package dev.schaefer.runalyze.mcp.domain;

import java.time.LocalDate;

/**
 * Training load metrics as commonly provided by Runalyze.
 *
 * @param date reference date
 * @param ctl  chronic training load (fitness)
 * @param atl  acute training load (fatigue)
 * @param tsb  training stress balance (form), typically {@code ctl - atl}
 * @param acwr acute:chronic workload ratio
 */
public record TrainingLoadMetrics(LocalDate date, Double ctl, Double atl, Double tsb, Double acwr) {

    /**
     * Returns the configured TSB or derives it from CTL and ATL when it is missing.
     *
     * @return training stress balance or {@code null} if it cannot be determined
     */
    public Double effectiveTsb() {
        if (tsb != null) {
            return tsb;
        }
        if (ctl != null && atl != null) {
            return ctl - atl;
        }
        return null;
    }
}
