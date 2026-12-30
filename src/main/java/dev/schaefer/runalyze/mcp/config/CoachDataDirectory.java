package dev.schaefer.runalyze.mcp.config;

import java.nio.file.Path;
import java.util.Objects;

/**
 * Configured directory for persistent runtime data such as the latest recommendation.
 *
 * @param path absolute, normalised data directory path
 */
public record CoachDataDirectory(Path path) {

    /** Default configured data directory. */
    public static final String DEFAULT_RAW = "./data";

    public CoachDataDirectory {
        Objects.requireNonNull(path, "path must not be null");
        path = path.toAbsolutePath().normalize();
    }

    /**
     * Parses and validates a configured data directory value.
     *
     * @param rawValue configured directory value
     * @return validated data directory
     * @throws IllegalArgumentException if the value is null or blank
     */
    public static CoachDataDirectory parse(String rawValue) {
        if (rawValue == null || rawValue.isBlank()) {
            throw new IllegalArgumentException("coach.data-dir must not be blank");
        }
        return new CoachDataDirectory(Path.of(rawValue.trim()));
    }
}
