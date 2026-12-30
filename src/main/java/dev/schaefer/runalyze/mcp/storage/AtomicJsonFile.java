package dev.schaefer.runalyze.mcp.storage;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.UUID;

/**
 * Shared helper for reading and atomically writing JSON documents in the data directory.
 *
 * <p>Writes go to a temporary file in the same directory and are moved into place
 * atomically (with a non-atomic fallback when the filesystem does not support it), so a
 * failed write never leaves a partially written document. All failures are translated
 * through the caller's storage exception factory without embedding raw file contents.
 */
final class AtomicJsonFile {

    private static final ObjectMapper MAPPER = JsonMapper.builder().findAndAddModules().build();

    private AtomicJsonFile() {
    }

    /**
     * Factory creating a sanitised storage exception.
     */
    @FunctionalInterface
    interface ExceptionFactory {
        RuntimeException create(String message, Throwable cause);
    }

    /**
     * Reads a JSON document from disk.
     *
     * @param file           existing file to read
     * @param type           target JSON type
     * @param emptyMessage   error message when the document is null
     * @param failureMessage error message when reading or parsing fails
     * @param exceptions     storage exception factory
     * @param <T>            target type
     * @return parsed non-null document
     */
    static <T> T read(
            Path file,
            Class<T> type,
            String emptyMessage,
            String failureMessage,
            ExceptionFactory exceptions) {
        try {
            byte[] bytes = Files.readAllBytes(file);
            T value = MAPPER.readValue(bytes, type);
            if (value == null) {
                throw exceptions.create(emptyMessage, null);
            }
            return value;
        } catch (IOException | JacksonException e) {
            throw exceptions.create(failureMessage, e);
        }
    }

    /**
     * Writes a JSON document atomically to the target path inside the data directory.
     *
     * @param dataDirectory  directory that contains the target file
     * @param target         target file path
     * @param payload        JSON-serialisable payload
     * @param failureMessage error message when writing fails
     * @param exceptions     storage exception factory
     */
    static void write(
            Path dataDirectory,
            Path target,
            Object payload,
            String failureMessage,
            ExceptionFactory exceptions) {
        Path temporaryFile = null;
        try {
            Files.createDirectories(dataDirectory);
            byte[] bytes = MAPPER.writerWithDefaultPrettyPrinter().writeValueAsBytes(payload);
            temporaryFile = dataDirectory.resolve(
                    target.getFileName() + "." + UUID.randomUUID() + ".tmp");
            Files.write(temporaryFile, bytes);
            moveAtomically(temporaryFile, target);
            temporaryFile = null;
        } catch (IOException | JacksonException e) {
            throw exceptions.create(failureMessage, e);
        } finally {
            deleteTemporaryFile(temporaryFile);
        }
    }

    private static void moveAtomically(Path source, Path target) throws IOException {
        try {
            Files.move(source, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(source, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static void deleteTemporaryFile(Path temporaryFile) {
        if (temporaryFile == null) {
            return;
        }
        try {
            Files.deleteIfExists(temporaryFile);
        } catch (IOException expected) {
            // Best-effort cleanup; the temporary file is never read as persisted data.
        }
    }
}
