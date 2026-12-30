package dev.schaefer.runalyze.mcp.api;

import jakarta.inject.Inject;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.ExceptionMapper;
import jakarta.ws.rs.ext.Provider;
import org.jboss.logging.Logger;

/**
 * Last-resort mapper ensuring unexpected failures never expose exception messages, stack
 * traces, tokens or health data to clients.
 */
@Provider
public class GenericExceptionMapper implements ExceptionMapper<Exception> {

    private static final Logger LOG = Logger.getLogger(GenericExceptionMapper.class);

    private final ApiErrors errors;

    @Inject
    public GenericExceptionMapper(ApiErrors errors) {
        this.errors = errors;
    }

    @Override
    public Response toResponse(Exception exception) {
        Response.Status status = Response.Status.INTERNAL_SERVER_ERROR;
        String code = "INTERNAL_ERROR";
        if (exception instanceof WebApplicationException webApplicationException) {
            Response original = webApplicationException.getResponse();
            int statusCode = original == null
                    ? Response.Status.INTERNAL_SERVER_ERROR.getStatusCode()
                    : original.getStatus();
            status = Response.Status.fromStatusCode(statusCode);
            if (status == null) {
                status = statusCode >= 500
                        ? Response.Status.INTERNAL_SERVER_ERROR
                        : Response.Status.BAD_REQUEST;
            }
            code = genericCodeFor(statusCode);
        }
        String detail = status.getStatusCode() >= 500
                ? "class=" + exception.getClass().getName()
                : "class=" + exception.getClass().getSimpleName();
        return errors.failure(LOG, status, code, detail);
    }

    private String genericCodeFor(int statusCode) {
        return switch (statusCode) {
            case 400 -> "BAD_REQUEST";
            case 404 -> "NOT_FOUND";
            case 405 -> "METHOD_NOT_ALLOWED";
            case 415 -> "UNSUPPORTED_MEDIA_TYPE";
            default -> statusCode >= 500 ? "INTERNAL_ERROR" : "REQUEST_FAILED";
        };
    }
}
