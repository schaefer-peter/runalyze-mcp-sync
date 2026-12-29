package dev.schaefer.runalyze.mcp.mcp;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * Shared JSON mapper used by the MCP client and metric mapping layer.
 */
final class McpJson {

    private static final ObjectMapper MAPPER = new JsonMapper();

    private McpJson() {
    }

    static ObjectMapper mapper() {
        return MAPPER;
    }

    static String write(Object value) {
        return MAPPER.writeValueAsString(value);
    }

    static JsonNode readObject(String json, String toolName) {
        if (json == null || json.isBlank()) {
            throw invalidResponse(toolName);
        }
        try {
            JsonNode node = MAPPER.readTree(json);
            if (node == null || !node.isObject()) {
                throw invalidResponse(toolName);
            }
            return node;
        } catch (JacksonException e) {
            throw invalidResponse(toolName);
        }
    }

    static McpClientException invalidResponse(String toolName) {
        return new McpClientException("Runalyze MCP tool '" + toolName + "' returned an invalid response");
    }
}
