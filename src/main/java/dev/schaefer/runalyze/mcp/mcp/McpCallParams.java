package dev.schaefer.runalyze.mcp.mcp;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.Map;

/**
 * Parameters of an MCP {@code tools/call} request.
 *
 * @param name      tool name
 * @param arguments tool arguments
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record McpCallParams(String name, Map<String, Object> arguments) {
}
