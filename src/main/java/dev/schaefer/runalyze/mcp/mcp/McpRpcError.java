package dev.schaefer.runalyze.mcp.mcp;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * JSON-RPC error object.
 *
 * @param code    JSON-RPC error code
 * @param message human-readable error message
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record McpRpcError(Integer code, String message) {
}
