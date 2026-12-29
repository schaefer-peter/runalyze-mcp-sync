package dev.schaefer.runalyze.mcp.mcp;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * A single content block of an MCP tool result.
 *
 * @param type content type, typically {@code text}
 * @param text textual payload for {@code text} content
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record McpContent(String type, String text) {
}
