package dev.schaefer.runalyze.mcp.storage;

import dev.schaefer.runalyze.mcp.config.CoachDataDirectory;
import dev.schaefer.runalyze.mcp.domain.TrainingRecommendation;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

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

    private static final ObjectMapper MAPPER = JsonMapper.builder().findAndAddModules().build();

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
        try {
            byte[] bytes = Files.readAllBytes(recommendationFile);
            TrainingRecommendation recommendation = MAPPER.readValue(bytes, TrainingRecommendation.class);
            if (recommendation == null) {
                throw new RecommendationStorageException("Stored latest recommendation is empty");
            }
            return Optional.of(recommendation);
        } catch (IOException | JacksonException e) {
            throw new RecommendationStorageException("Unable to read stored latest recommendation", e);
        }
    }

    @Override
    public void save(TrainingRecommendation recommendation) {
        Objects.requireNonNull(recommendation, "recommendation must not be null");
        Path temporaryFile = null;
        try {
            Files.createDirectories(dataDirectory);
            byte[] payload = MAPPER.writerWithDefaultPrettyPrinter()
                    .writeValueAsBytes(recommendation);
            temporaryFile = dataDirectory.resolve(FILE_NAME + "." + UUID.randomUUID() + ".tmp");
            Files.write(temporaryFile, payload);
            moveAtomically(temporaryFile, recommendationFile);
            temporaryFile = null;
        } catch (IOException | JacksonException e) {
            throw new RecommendationStorageException("Unable to persist latest recommendation", e);
        } finally {
            deleteTemporaryFile(temporaryFile);
        }
    }

    private void moveAtomically(Path source, Path target) throws IOException {
        try {
            Files.move(source, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(source, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private void deleteTemporaryFile(Path temporaryFile) {
        if (temporaryFile == null) {
            return;
        }
        try {
            Files.deleteIfExists(temporaryFile);
        } catch (IOException expected) {
            // Best-effort cleanup; the temporary file is never read as the latest recommendation.
        }
    }
}
