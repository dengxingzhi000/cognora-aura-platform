package com.cognora.platform.agent.runtime;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.cognora.platform.agent.dto.AgentIdentity;
import com.cognora.platform.agent.dto.AssistanceFeedbackRequest;
import com.cognora.platform.agent.dto.AssistancePredictRequest;
import com.cognora.platform.agent.dto.BrowserTaskRequest;
import com.cognora.platform.agent.dto.ChatRequest;
import com.cognora.platform.agent.dto.KnowledgeDocumentRequest;
import com.cognora.platform.agent.dto.KnowledgeImportRequest;
import com.cognora.platform.agent.dto.KnowledgePreviewRequest;
import com.cognora.platform.agent.dto.OpsActionRequest;
import com.cognora.platform.agent.dto.WorkflowRunRequest;
import com.cognora.platform.agent.dto.WritingAssistanceRequest;
import com.cognora.platform.agent.task.AgentTaskRecord;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Builds the runtime request bodies from the BFF's DTOs.
 *
 * <p>Fields that identify the caller (tenant, user, role) are only ever taken from the trusted
 * {@link AgentIdentity} resolved by the security context, never from the client request.
 */
@Component
@RequiredArgsConstructor
public class AgentPayloads {

    private final ObjectMapper objectMapper;

    public Map<String, Object> chat(ChatRequest request, AgentIdentity identity, AgentTaskRecord task) {
        Map<String, Object> payload = new HashMap<>();
        payload.put("message", request.message());
        putIfPresent(payload, "session_id", request.sessionId());
        payload.put("tenant_id", identity.tenantId());
        payload.put("user_id", identity.userId());
        payload.put("role", identity.role());
        putIfPresent(payload, "assistance_prediction_id", request.assistancePredictionId());
        if (task != null) {
            payload.put("task_id", task.externalTaskId());
        }
        return payload;
    }

    public Map<String, Object> assistancePredict(AssistancePredictRequest request) {
        return Map.of(
                "session_id", request.sessionId(),
                "signals", objectMapper.convertValue(request.signals(), Map.class),
                "recent_events", objectMapper.convertValue(request.recentEvents(), List.class));
    }

    public Map<String, Object> assistanceFeedback(AssistanceFeedbackRequest request) {
        Map<String, Object> payload = new HashMap<>();
        payload.put("needed_assistance", request.neededAssistance());
        payload.put("assistance_used", request.assistanceUsed());
        payload.put("task_succeeded", request.taskSucceeded());
        payload.put("source", request.source());
        putIfPresent(payload, "knowledge_helpful", request.knowledgeHelpful());
        putIfPresent(payload, "knowledge_article_id", request.knowledgeArticleId());
        return payload;
    }

    public Map<String, Object> workflowRun(WorkflowRunRequest request, AgentIdentity identity, String runId) {
        Map<String, Object> payload = new HashMap<>();
        payload.put("input", request.input());
        payload.put("run_id", runId);
        payload.put("tenant_id", identity.tenantId());
        payload.put("user_id", identity.userId());
        return payload;
    }

    public Map<String, Object> knowledgeIngest(KnowledgeDocumentRequest request) {
        Map<String, Object> payload = new HashMap<>();
        payload.put("document_id", request.documentId());
        payload.put("text", request.text());
        payload.put("department", defaultIfBlank(request.department(), "general"));
        payload.put("permission", defaultIfBlank(request.permission(), "employee"));
        payload.put("version", defaultIfBlank(request.version(), "v1"));
        return payload;
    }

    public Map<String, Object> knowledgePreview(KnowledgePreviewRequest request) {
        Map<String, Object> payload = new HashMap<>();
        payload.put("text", request.text());
        payload.put("limit", request.limit() == null ? 3 : request.limit());
        return payload;
    }

    public Map<String, Object> knowledgeImport(KnowledgeImportRequest request) {
        Map<String, Object> payload = new HashMap<>();
        putIfPresent(payload, "staged_id", request.stagedId());
        putIfPresent(payload, "text", request.text());
        putIfPresent(payload, "document_id", request.documentId());
        if (request.documents() != null && !request.documents().isEmpty()) {
            List<Map<String, Object>> documents = new java.util.ArrayList<>();
            for (KnowledgeImportRequest.DocumentRef ref : request.documents()) {
                Map<String, Object> document = new HashMap<>();
                document.put("staged_id", ref.stagedId());
                if (ref.documentId() != null && !ref.documentId().isBlank()) {
                    document.put("document_id", ref.documentId());
                }
                documents.add(document);
            }
            payload.put("documents", documents);
        }
        payload.put("version", defaultIfBlank(request.version(), "v1"));
        payload.put("department", defaultIfBlank(request.department(), "general"));
        payload.put("permission", defaultIfBlank(request.permission(), "employee"));
        return payload;
    }

    public Map<String, Object> browserTask(BrowserTaskRequest request, AgentIdentity identity) {
        Map<String, Object> target = new LinkedHashMap<>();
        target.put("system", request.target().system());
        target.put("url", request.target().url());
        Map<String, Object> payload = new HashMap<>();
        payload.put("taskType", request.taskType());
        payload.put("tenantId", identity.tenantId());
        payload.put("userId", identity.userId());
        payload.put("target", target);
        payload.put("input", request.input());
        payload.put("executionMode", request.executionMode());
        return payload;
    }

    public JsonNode chatTaskPayload(String message) {
        return objectMapper.createObjectNode().put("message", message);
    }

    public JsonNode workflowTaskPayload(String workflow, String runId) {
        return objectMapper.createObjectNode().put("workflow", workflow).put("runId", runId);
    }

    public Map<String, Object> opsAction(OpsActionRequest request) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("action", request.action());
        putIfPresent(payload, "profile", request.profile());
        putIfPresent(payload, "services", request.services());
        putIfPresent(payload, "service", request.service());
        putIfPresent(payload, "image", request.image());
        payload.put("apply", request.apply());
        return payload;
    }

    public Map<String, Object> writing(WritingAssistanceRequest request) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("scene", request.scene());
        payload.put("action", request.action());
        payload.put("content", request.content());
        payload.put("context", request.context());
        payload.put("max_length", request.maxLength());
        payload.put("language", request.language());
        return payload;
    }

    private static void putIfPresent(Map<String, Object> payload, String key, Object value) {
        if (value != null) {
            payload.put(key, value);
        }
    }

    private static String defaultIfBlank(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value;
    }

    private static void putIfPresent(Map<String, Object> payload, String key, String value) {
        if (value != null && !value.isBlank()) {
            payload.put(key, value);
        }
    }
}
