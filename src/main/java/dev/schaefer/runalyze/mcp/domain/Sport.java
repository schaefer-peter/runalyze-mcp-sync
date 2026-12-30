package dev.schaefer.runalyze.mcp.domain;

/**
 * Sports supported by the coach.
 */
public enum Sport {
    RUNNING,
    KETTLEBELL,
    BODYWEIGHT,
    YOGA;

    /**
     * Parses a configured or client-supplied sport name.
     *
     * @param rawValue raw sport name
     * @return matching sport
     * @throws IllegalArgumentException if the value is blank or unknown
     */
    public static Sport parse(String rawValue) {
        return EnumParsing.parse(Sport.class, rawValue, "sport");
    }
}
