package com.cognora.platform.agent.service;

import com.cognora.platform.agent.client.AgentRuntimeClient;
import com.cognora.platform.agent.client.AgentRuntimeClient.RuntimeResponse;
import com.cognora.platform.agent.dto.AgentIdentity;
import com.cognora.platform.agent.exception.RuntimeCallException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Aggregates the enterprise and browser runtime capability catalogs.
 *
 * <p>A runtime that is restarting must not take the workbench down with it, so each side degrades
 * to its defaults independently.
 */
@Component
@RequiredArgsConstructor
public class AgentCapabilityService {

    private final AgentRuntimeClient client;
    private final ObjectMapper objectMapper;

    public Object capabilities(AgentIdentity identity) {
        ObjectNode result = objectMapper.createObjectNode();
        result.set("enterprise", enterpriseCapabilities(identity));
        result.set("browser", browserCapabilities(identity));
        return objectMapper.convertValue(result, Object.class);
    }

    private ObjectNode enterpriseCapabilities(AgentIdentity identity) {
        ObjectNode capabilities = objectMapper.createObjectNode();
        capabilities.putArray("tools");
        capabilities.put("knowledge", false);
        capabilities.put("memory", false);
        capabilities.put("workflows", false);
        capabilities.put("mcpInstalled", false);
        capabilities.put("writingAssistant", false);
        try {
            RuntimeResponse response = client.enterprise("GET", "/capabilities", null, null, identity);
            if (response.isSuccess()) {
                JsonNode body = response.body();
                capabilities.set("tools", body.path("tools").isArray() ? body.path("tools") : capabilities.get("tools"));
                capabilities.put("knowledge", body.path("knowledge").asBoolean(false));
                capabilities.put("memory", body.path("memory").asBoolean(false));
                capabilities.put("workflows", body.path("workflows").asBoolean(false));
                capabilities.put("mcpInstalled", body.path("mcpInstalled").asBoolean(body.path("mcp").asBoolean(false)));
                capabilities.put("writingAssistant", body.path("writingAssistant").asBoolean(false));
            }
        } catch (RuntimeCallException ignored) {
            // The workbench remains usable for the other runtime while one is restarting.
        }
        return capabilities;
    }

    private ObjectNode browserCapabilities(AgentIdentity identity) {
        ObjectNode capabilities = objectMapper.createObjectNode();
        ArrayNode tools = capabilities.putArray("tools");
        capabilities.putArray("workflows");
        capabilities.put("approvalRequiredForSensitiveActions", true);
        try {
            RuntimeResponse toolResponse = client.browser("GET", "/api/v1/browser/tools", null, null, identity);
            if (toolResponse.isSuccess() && toolResponse.body().path("tools").isArray()) {
                tools.addAll((ArrayNode) toolResponse.body().path("tools"));
            }
            RuntimeResponse workflowResponse = client.browser("GET", "/api/v1/browser/workflows", null, null, identity);
            if (workflowResponse.isSuccess() && workflowResponse.body().path("workflows").isArray()) {
                capabilities.set("workflows", workflowResponse.body().path("workflows"));
            }
        } catch (RuntimeCallException ignored) {
            // Partial capability reporting keeps the BFF available during runtime restarts.
        }
        return capabilities;
    }
}
