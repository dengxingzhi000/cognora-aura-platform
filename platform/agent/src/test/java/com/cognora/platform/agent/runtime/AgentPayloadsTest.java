package com.cognora.platform.agent.runtime;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import com.cognora.platform.agent.dto.AgentIdentity;
import com.cognora.platform.agent.dto.BrowserTaskRequest;
import com.cognora.platform.agent.dto.ChatRequest;
import com.cognora.platform.agent.dto.KnowledgeDocumentRequest;
import com.cognora.platform.agent.dto.OpsActionRequest;
import com.cognora.platform.agent.dto.WorkflowRunRequest;
import com.cognora.platform.agent.dto.WritingAssistanceRequest;
import com.cognora.platform.agent.task.AgentTaskRecord;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class AgentPayloadsTest {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final AgentPayloads payloads = new AgentPayloads(objectMapper);
    private final AgentIdentity identity = new AgentIdentity(
            "tenant-1", "user-1", "manager", "token", "device", null);

    @Test
    void chatPayloadCarriesTrustedIdentityAndTaskReferences() {
        AgentTaskRecord task = new AgentTaskRecord(UUID.randomUUID(),
                UUID.fromString("019a0aee-0000-7000-8000-000000000002"),
                UUID.fromString("019a0aee-0000-7000-8000-000000000003"),
                "ENTERPRISE", "task-1", "RUNNING", "hello", null, null,
                objectMapper.createObjectNode(), Instant.now(), Instant.now());

        Map<String, Object> payload = payloads.chat(
                new ChatRequest("hello", "session-1", null, "prediction-1"), identity, task);

        assertEquals("hello", payload.get("message"));
        assertEquals("session-1", payload.get("session_id"));
        assertEquals("tenant-1", payload.get("tenant_id"));
        assertEquals("user-1", payload.get("user_id"));
        assertEquals("manager", payload.get("role"));
        assertEquals("prediction-1", payload.get("assistance_prediction_id"));
        assertEquals("task-1", payload.get("task_id"));
        assertFalse(payload.containsKey("tenantId"));
        assertFalse(payload.containsKey("userId"));
    }

    @Test
    void chatPayloadOmitsOptionalReferences() {
        Map<String, Object> payload = payloads.chat(new ChatRequest("hello"), identity, null);

        assertEquals(Map.of("message", "hello", "tenant_id", "tenant-1",
                "user_id", "user-1", "role", "manager"), payload);
    }

    @Test
    void knowledgeIngestAppliesRuntimeDefaults() {
        Map<String, Object> payload = payloads.knowledgeIngest(
                new KnowledgeDocumentRequest("doc-1", "text", null, " ", null));

        assertEquals("doc-1", payload.get("document_id"));
        assertEquals("text", payload.get("text"));
        assertEquals("general", payload.get("department"));
        assertEquals("employee", payload.get("permission"));
        assertEquals("v1", payload.get("version"));
    }

    @Test
    void knowledgeIngestKeepsExplicitMetadata() {
        Map<String, Object> payload = payloads.knowledgeIngest(
                new KnowledgeDocumentRequest("doc-1", "text", "finance", "manager", "v2"));

        assertEquals("finance", payload.get("department"));
        assertEquals("manager", payload.get("permission"));
        assertEquals("v2", payload.get("version"));
    }

    @Test
    void browserTaskPayloadUsesTrustedIdentity() {
        BrowserTaskRequest request = new BrowserTaskRequest("product.create",
                new BrowserTaskRequest.Target("product", "http://localhost:3000/product"),
                Map.of("title", "Backpack"), "require_approval");

        Map<String, Object> payload = payloads.browserTask(request, identity);

        assertEquals("product.create", payload.get("taskType"));
        assertEquals("tenant-1", payload.get("tenantId"));
        assertEquals("user-1", payload.get("userId"));
        assertEquals(Map.of("system", "product", "url", "http://localhost:3000/product"), payload.get("target"));
        assertEquals("require_approval", payload.get("executionMode"));
    }

    @Test
    void workflowPayloadCarriesRunCorrelation() {
        Map<String, Object> payload = payloads.workflowRun(
                new WorkflowRunRequest(Map.of("question", "errors")), identity, "run-1");

        assertEquals(Map.of("question", "errors"), payload.get("input"));
        assertEquals("run-1", payload.get("run_id"));
        assertEquals("tenant-1", payload.get("tenant_id"));
        assertEquals("user-1", payload.get("user_id"));
    }

    @Test
    void opsActionPayloadKeepsOnlyPresentOptions() {
        Map<String, Object> payload = payloads.opsAction(
                new OpsActionRequest("RESTART", "agent", java.util.List.of("web"), null, null, false));

        assertEquals("RESTART", payload.get("action"));
        assertEquals("agent", payload.get("profile"));
        assertEquals(java.util.List.of("web"), payload.get("services"));
        assertEquals(false, payload.get("apply"));
        assertFalse(payload.containsKey("service"));
        assertFalse(payload.containsKey("image"));
    }

    @Test
    void writingPayloadForwardsSceneContract() {
        Map<String, Object> payload = payloads.writing(new WritingAssistanceRequest(
                "PRODUCT_DESCRIPTION", "GENERATE", "", Map.of("title", "Backpack"), 500, "zh-CN"));

        assertEquals("PRODUCT_DESCRIPTION", payload.get("scene"));
        assertEquals("GENERATE", payload.get("action"));
        assertEquals(Map.of("title", "Backpack"), payload.get("context"));
        assertEquals(500, payload.get("max_length"));
        assertEquals("zh-CN", payload.get("language"));
    }
}
