package dev.schaefer.runalyze.mcp.storage;

/**
 * Raised when persistent schedule-exception data cannot be read or written safely.
 */
public class ScheduleExceptionStorageException extends RuntimeException {

    /**
     * Creates a storage failure without embedding raw payloads or file contents.
     *
     * @param message sanitised description of the failure
     * @param cause   underlying failure
     */
    public ScheduleExceptionStorageException(String message, Throwable cause) {
        super(message, cause);
    }

    /**
     * Creates a storage failure without embedding raw payloads or file contents.
     *
     * @param message sanitised description of the failure
     */
    public ScheduleExceptionStorageException(String message) {
        super(message);
    }
}
