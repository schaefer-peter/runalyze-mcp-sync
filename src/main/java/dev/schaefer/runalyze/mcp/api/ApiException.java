package dev.schaefer.runalyze.mcp.api;

import jakarta.ws.rs.core.Response;

/**
 * API failure carrying an HTTP status and a stable generic error code.
 */
public class ApiException extends RuntimeException {

    private final Response.Status status;
    private final String code;

    /**
     * Creates an API failure with a generic, client-safe code.
     *
     * @param status HTTP status
     * @param code   stable generic error code
     */
    public ApiException(Response.Status status, String code) {
        super(code);
        this.status = status;
        this.code = code;
    }

    /**
     * Returns the HTTP status of this failure.
     *
     * @return HTTP status
     */
    public Response.Status status() {
        return status;
    }

    /**
     * Returns the stable generic error code of this failure.
     *
     * @return error code
     */
    public String code() {
        return code;
    }
}
