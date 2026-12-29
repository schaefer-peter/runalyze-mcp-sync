package dev.schaefer.runalyze.mcp.mcp;

/**
 * Thrown when communication with the Runalyze MCP server fails or a tool returns an error.
 */
public class McpClientException extends RuntimeException {

    public McpClientException(String message) {
        super(message);
    }

    public McpClientException(String message, Throwable cause) {
        super(message, cause);
    }
}
