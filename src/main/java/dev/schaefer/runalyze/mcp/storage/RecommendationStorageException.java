package dev.schaefer.runalyze.mcp.storage;

/**
 * Raised when persistent recommendation data cannot be read or written safely.
 */
public class RecommendationStorageException extends RuntimeException {

    /**
     * Creates a storage failure without embedding raw payloads or file contents.
     *
     * @param message sanitised description of the failure
     * @param cause   underlying failure
     */
    public RecommendationStorageException(String message, Throwable cause) {
        super(message, cause);
    }

    /**
     * Creates a storage failure without embedding raw payloads or file contents.
     *
     * @param message sanitised description of the failure
     */
    public RecommendationStorageException(String message) {
        super(message);
    }
}
