package dev.schaefer.runalyze.mcp.storage;

/**
 * Shared base class for persistent coach storage failures.
 *
 * <p>Messages are sanitised descriptions and never embed raw payloads or file contents.
 */
public class StorageException extends RuntimeException {

    /**
     * Creates a storage failure without embedding raw payloads or file contents.
     *
     * @param message sanitised description of the failure
     * @param cause   underlying failure
     */
    protected StorageException(String message, Throwable cause) {
        super(message, cause);
    }

    /**
     * Creates a storage failure without embedding raw payloads or file contents.
     *
     * @param message sanitised description of the failure
     */
    protected StorageException(String message) {
        super(message);
    }
}
