package dev.schaefer.runalyze.mcp.api;

import dev.schaefer.runalyze.mcp.config.CoachDataDirectory;
import dev.schaefer.runalyze.mcp.storage.JsonScheduleExceptionStore;
import dev.schaefer.runalyze.mcp.storage.LatestRecommendationStore;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

final class TestDataFiles {

    private TestDataFiles() {
    }

    static void deleteAll(CoachDataDirectory dataDirectory) {
        try {
            delete(dataDirectory.path().resolve(LatestRecommendationStore.FILE_NAME));
            delete(dataDirectory.path().resolve(JsonScheduleExceptionStore.FILE_NAME));
        } catch (IOException e) {
            throw new AssertionError("Unable to clean coach test data files", e);
        }
    }

    private static void delete(Path file) throws IOException {
        Files.deleteIfExists(file);
    }
}
