package dev.schaefer.runalyze.mcp.mcp;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;

/**
 * Result payload of an MCP {@code tools/call} response.
 *
 * @param content list of content blocks returned by the tool
 * @param isError whether the tool execution failed
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record McpToolResult(List<McpContent> content, Boolean isError) {
}
