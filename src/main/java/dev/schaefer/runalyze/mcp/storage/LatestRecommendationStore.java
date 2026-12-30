package dev.schaefer.runalyze.mcp.storage;

import dev.schaefer.runalyze.mcp.config.CoachDataDirectory;
import dev.schaefer.runalyze.mcp.domain.TrainingRecommendation;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;
import java.util.Optional;

/**
 * Persists the latest valid recommendation as an atomic JSON document in the configured
 * data directory.
 *
 * <p>Writes go to a temporary file in the same directory and are moved into place
 * atomically, so a failed write never replaces the previous valid recommendation.
 */
@ApplicationScoped
public class LatestRecommendationStore implements RecommendationStore {

    /** File name of the persisted latest recommendation inside the data directory. */
    public static final String FILE_NAME = "latest-recommendation.json";

    private final Path dataDirectory;
    private final Path recommendationFile;

    /**
     * Creates a file-backed store for the configured data directory.
     *
     * @param dataDirectory configured data directory
     */
    @Inject
    public LatestRecommendationStore(CoachDataDirectory dataDirectory) {
        this.dataDirectory = dataDirectory.path();
        this.recommendationFile = dataDirectory.path().resolve(FILE_NAME);
    }

    @Override
    public Optional<TrainingRecommendation> loadLatest() {
        if (!Files.exists(recommendationFile)) {
            return Optional.empty();
        }
        TrainingRecommendation recommendation = AtomicJsonFile.read(
                recommendationFile,
                TrainingRecommendation.class,
                "Stored latest recommendation is empty",
                "Unable to read stored latest recommendation",
                RecommendationStorageException::new);
        return Optional.of(recommendation);
    }

    @Override
    public void save(TrainingRecommendation recommendation) {
        Objects.requireNonNull(recommendation, "recommendation must not be null");
        AtomicJsonFile.write(
                dataDirectory,
                recommendationFile,
                recommendation,
                "Unable to persist latest recommendation",
                RecommendationStorageException::new);
    }
}
