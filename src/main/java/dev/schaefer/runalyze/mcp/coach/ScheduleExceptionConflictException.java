package dev.schaefer.runalyze.mcp.coach;

/**
 * Raised when a schedule exception contradicts the weekly rhythm or another stored exception.
 *
 * <p>The message is internal and never returned to API clients; the API maps this failure to
 * a stable generic error code.
 */
public class ScheduleExceptionConflictException extends RuntimeException {

    /**
     * Creates a conflict failure with an internal reason.
     *
     * @param message internal conflict reason
     */
    public ScheduleExceptionConflictException(String message) {
        super(message);
    }
}
