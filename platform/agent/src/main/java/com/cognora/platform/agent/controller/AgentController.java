package com.cognora.platform.agent.controller;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.cognora.platform.agent.api.AgentPatterns;
import com.cognora.platform.agent.client.AgentRuntimeClient;
import com.cognora.platform.agent.client.AgentRuntimeClient.RuntimeResponse;
import com.cognora.platform.agent.dto.AgentIdentity;
import com.cognora.platform.agent.dto.ApprovalDecisionRequest;
import com.cognora.platform.agent.dto.AssistanceFeedbackRequest;
import com.cognora.platform.agent.dto.AssistancePredictRequest;
import com.cognora.platform.agent.dto.BrowserTaskRequest;
import com.cognora.platform.agent.dto.ChatRequest;
import com.cognora.platform.agent.dto.KnowledgeDocumentRequest;
import com.cognora.platform.agent.dto.KnowledgeImportRequest;
import com.cognora.platform.agent.dto.KnowledgePreviewRequest;
import com.cognora.platform.agent.dto.WorkflowRunRequest;
import com.cognora.platform.agent.exception.RuntimeCallException;
import com.cognora.platform.agent.identity.AgentIdentityResolver;
import com.cognora.platform.agent.request.IdempotencyKey;
import com.cognora.platform.agent.request.PageRequest;
import com.cognora.platform.agent.runtime.AgentPayloads;
import com.cognora.platform.agent.runtime.AgentRuntimeOperations;
import com.cognora.platform.agent.service.AgentCapabilityService;
import com.cognora.platform.agent.task.AgentTaskStatuses;
import com.cognora.platform.agent.task.AgentTaskTracker;
import com.cognora.platform.agent.task.AgentTaskTypes;
import com.cognora.platform.common.constant.HttpHeaderConstants;
import com.cognora.platform.common.log.annotation.AuditLog;
import com.cognora.platform.common.response.ApiResponse;
import com.fasterxml.jackson.databind.node.ObjectNode;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

/**
 * HTTP surface of the enterprise and browser agent runtimes.
 *
 * <p>Routing, authorization and audit annotations only: identity resolution lives in
 * {@link AgentIdentityResolver}, request bodies in {@link AgentPayloads}, response mapping in
 * {@link AgentRuntimeOperations} and task-center bookkeeping in {@link AgentTaskTracker}.
 */
@RestController
@RequestMapping("/api/v1/agent")
@RequiredArgsConstructor
public class AgentController {

    private static final long KNOWLEDGE_UPLOAD_MAX_BYTES = 20L * 1024 * 1024;
    private static final int KNOWLEDGE_UPLOAD_MAX_FILES = 20;

    private final AgentRuntimeClient client;
    private final AgentRuntimeOperations operations;
    private final AgentPayloads payloads;
    private final AgentCapabilityService capabilityService;
    private final AgentTaskTracker taskTracker;

    @GetMapping("/capabilities")
    @PreAuthorize("hasAuthority('agent:capabilities:view')")
    public ApiResponse<Object> capabilities() {
        return ApiResponse.success(capabilityService.capabilities(AgentIdentityResolver.current()));
    }

    @PostMapping("/chat")
    @PreAuthorize("hasAuthority('agent:chat:run')")
    @AuditLog(operation = "执行企业 Agent 任务", businessType = "AGENT", riskLevel = 2,
            recordParams = false, recordResult = false)
    public ResponseEntity<ApiResponse<Object>> chat(@Valid @RequestBody ChatRequest request) {
        AgentIdentity identity = AgentIdentityResolver.current();
        RuntimeResponse response = taskTracker.track(identity, AgentTaskTypes.ENTERPRISE, request.message(),
                payloads.chatTaskPayload(request.message()),
                task -> client.enterprise("POST", "/chat", null, payloads.chat(request, identity, task), identity));
        return operations.forward(response);
    }

    @PostMapping("/assistance/predict")
    @PreAuthorize("hasAuthority('agent:assistance:predict')")
    @AuditLog(operation = "生成 AI 介入预测", businessType = "AGENT_ASSISTANCE", riskLevel = 2,
            recordParams = false, recordResult = false)
    public ResponseEntity<ApiResponse<Object>> predictAssistance(
            @Valid @RequestBody AssistancePredictRequest request) {
        return forwardEnterprise("POST", "/assistance/predict", null, payloads.assistancePredict(request));
    }

    @PostMapping("/assistance/predictions/{predictionId}/feedback")
    @PreAuthorize("hasAuthority('agent:assistance:feedback')")
    @AuditLog(operation = "反馈 AI 介入预测结果", businessType = "AGENT_ASSISTANCE", riskLevel = 2,
            recordParams = false, recordResult = false)
    public ResponseEntity<ApiResponse<Object>> feedbackAssistance(
            @PathVariable @NotBlank @Size(max = 128) @Pattern(regexp = AgentPatterns.SAFE_ID) String predictionId,
            @Valid @RequestBody AssistanceFeedbackRequest request) {
        return forwardEnterprise("POST", "/assistance/predictions/" + predictionId + "/feedback",
                null, payloads.assistanceFeedback(request));
    }

    @GetMapping("/assistance/model/status")
    @PreAuthorize("hasAuthority('agent:assistance:model:view')")
    public ResponseEntity<ApiResponse<Object>> assistanceModelStatus() {
        return forwardEnterprise("GET", "/assistance/model/status", null, null);
    }

    @GetMapping("/assistance/dashboard/data")
    @PreAuthorize("hasAuthority('agent:assistance:dashboard:view')")
    public ResponseEntity<ApiResponse<Object>> assistanceDashboardData() {
        return forwardEnterprise("GET", "/assistance/dashboard/data", null, null);
    }

    @PostMapping("/chat/async")
    @PreAuthorize("hasAuthority('agent:chat:async')")
    @AuditLog(operation = "异步执行企业 Agent 任务", businessType = "AGENT", riskLevel = 2,
            recordParams = false, recordResult = false)
    public ResponseEntity<ApiResponse<Object>> chatAsync(@Valid @RequestBody ChatRequest request) {
        AgentIdentity identity = AgentIdentityResolver.current();
        AgentTaskTracker.AsyncExecution execution = taskTracker.trackAsync(identity, request.message(),
                payloads.chatTaskPayload(request.message()),
                task -> client.enterprise("POST", "/chat/async", null, payloads.chat(request, identity, task), identity));
        RuntimeResponse response = execution.response();
        if (response.isSuccess() && response.body().isObject() && execution.task() != null) {
            ObjectNode body = (ObjectNode) response.body().deepCopy();
            body.put("agent_task_id", execution.task().externalTaskId());
            return ResponseEntity.status(response.status()).body(ApiResponse.success(operations.json(body)));
        }
        return operations.forward(response);
    }

    @GetMapping("/chat/tasks/{taskId}")
    @PreAuthorize("hasAuthority('agent:chat:task:get')")
    public ResponseEntity<ApiResponse<Object>> taskStatus(@PathVariable String taskId) {
        AgentIdentity identity = AgentIdentityResolver.current();
        RuntimeResponse response;
        try {
            response = client.enterprise("GET", "/tasks/" + taskId, null, null, identity);
        } catch (RuntimeCallException e) {
            taskTracker.recordStatusLookupFailure(identity, taskId, e);
            throw e;
        }
        taskTracker.recordStatusLookup(identity, response);
        return operations.forward(response);
    }

    @GetMapping("/chat/sessions/{sessionId}")
    @PreAuthorize("hasAuthority('agent:chat:history')")
    public ResponseEntity<ApiResponse<Object>> chatHistory(@PathVariable String sessionId) {
        return forwardEnterprise("GET", "/chat/sessions/" + sessionId, null, null);
    }

    @PostMapping("/workflows/{name}/runs")
    @PreAuthorize("hasAuthority('agent:workflows:run')")
    @AuditLog(operation = "运行企业 Agent 工作流", businessType = "AGENT_WORKFLOW", riskLevel = 2,
            recordParams = false, recordResult = false)
    public ResponseEntity<ApiResponse<Object>> runWorkflow(
            @PathVariable @NotBlank @Size(max = 80) @Pattern(regexp = "[a-z0-9_-]+") String name,
            @Valid @RequestBody WorkflowRunRequest request) {
        AgentIdentity identity = AgentIdentityResolver.current();
        String runId = UUID.randomUUID().toString();
        RuntimeResponse response = taskTracker.track(identity, AgentTaskTypes.WORKFLOW, name,
                payloads.workflowTaskPayload(name, runId),
                task -> client.enterprise("POST", "/workflows/" + name + "/runs", null,
                        payloads.workflowRun(request, identity, runId), identity));
        return operations.forward(response);
    }

    @PostMapping("/workflow/expense/execute")
    @PreAuthorize("hasAuthority('agent:workflows:expense:execute')")
    @AuditLog(operation = "执行报销审批工作流", businessType = "AGENT", riskLevel = 3,
            recordParams = false, recordResult = false)
    public ResponseEntity<ApiResponse<Object>> executeExpense(@RequestBody Map<String, Object> payload) {
        return forwardEnterprise("POST", "/workflow/expense/execute", null, payload);
    }

    @PostMapping("/workflow/expense/{threadId}/resume")
    @PreAuthorize("hasAuthority('agent:workflows:expense:resume')")
    @AuditLog(operation = "恢复报销审批工作流", businessType = "AGENT_APPROVAL", riskLevel = 3,
            recordParams = false, recordResult = false)
    public ResponseEntity<ApiResponse<Object>> resumeExpense(@PathVariable String threadId,
                                                             @RequestBody(required = false) Map<String, Object> payload) {
        return forwardEnterprise("POST", "/workflow/expense/" + threadId + "/resume",
                null, payload == null ? Map.of() : payload);
    }

    @GetMapping("/knowledge/documents")
    @PreAuthorize("hasAuthority('agent:knowledge:view')")
    public ResponseEntity<ApiResponse<Object>> knowledgeDocuments(
            @RequestParam(defaultValue = "20") int limit,
            @RequestParam(defaultValue = "0") int offset) {
        PageRequest page = new PageRequest(limit, offset);
        return forwardEnterprise("GET", "/knowledge/documents",
                "limit=" + page.limit() + "&offset=" + page.offset(), null);
    }

    @GetMapping("/knowledge/documents/{documentId}/{version}")
    @PreAuthorize("hasAuthority('agent:knowledge:view')")
    public ResponseEntity<ApiResponse<Object>> knowledgeDocument(
            @PathVariable @NotBlank @Size(max = 128) @Pattern(regexp = AgentPatterns.DOCUMENT_ID) String documentId,
            @PathVariable @NotBlank @Size(max = 128) @Pattern(regexp = AgentPatterns.DOCUMENT_ID) String version) {
        return forwardEnterprise("GET", "/knowledge/documents/" + documentId + "/" + version, null, null);
    }

    @PostMapping("/knowledge/documents")
    @PreAuthorize("hasAuthority('agent:knowledge:manage')")
    @AuditLog(operation = "录入 Agent 知识文档", businessType = "AGENT_KNOWLEDGE", riskLevel = 2,
            recordParams = false, recordResult = false)
    public ResponseEntity<ApiResponse<Object>> ingestKnowledge(
            @Valid @RequestBody KnowledgeDocumentRequest request) {
        return forwardEnterprise("POST", "/knowledge/documents", null, payloads.knowledgeIngest(request));
    }

    @PostMapping("/knowledge/documents/preview")
    @PreAuthorize("hasAuthority('agent:knowledge:manage')")
    public ResponseEntity<ApiResponse<Object>> previewKnowledge(
            @Valid @RequestBody KnowledgePreviewRequest request) {
        return forwardEnterprise("POST", "/knowledge/documents/preview", null,
                payloads.knowledgePreview(request));
    }

    /**
     * 批量上传只做「抽取 + 暂存 + 预览」，真正入库要再调一次 /knowledge/imports，
     * 这样用户能先看到每个文件的分片结果再决定是否覆盖同名文档。
     */
    @PostMapping(value = "/knowledge/documents/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('agent:knowledge:manage')")
    @AuditLog(operation = "上传 Agent 知识文档", businessType = "AGENT_KNOWLEDGE", riskLevel = 2,
            recordParams = false, recordResult = false)
    public ResponseEntity<ApiResponse<Object>> uploadKnowledge(
            @RequestPart("files") List<MultipartFile> files) throws IOException {
        if (files == null || files.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "at least one file is required");
        }
        if (files.size() > KNOWLEDGE_UPLOAD_MAX_FILES) {
            throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE,
                    "at most " + KNOWLEDGE_UPLOAD_MAX_FILES + " files per upload");
        }
        long total = 0;
        List<AgentRuntimeClient.MultipartPart> parts = new ArrayList<>(files.size());
        for (MultipartFile file : files) {
            if (file == null || file.isEmpty()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "each file must not be empty");
            }
            total += file.getSize();
            if (total > KNOWLEDGE_UPLOAD_MAX_BYTES) {
                throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE,
                        "upload exceeds " + (KNOWLEDGE_UPLOAD_MAX_BYTES / 1024 / 1024) + " MB");
            }
            parts.add(new AgentRuntimeClient.MultipartPart(
                    file.getOriginalFilename(), file.getContentType(), file.getBytes()));
        }
        return operations.forward(client.enterpriseMultipart(
                "/knowledge/documents/upload", parts, AgentIdentityResolver.current()));
    }

    @PostMapping("/knowledge/imports")
    @PreAuthorize("hasAuthority('agent:knowledge:manage')")
    @AuditLog(operation = "提交 Agent 知识导入", businessType = "AGENT_KNOWLEDGE", riskLevel = 2,
            recordParams = false, recordResult = false)
    public ResponseEntity<ApiResponse<Object>> createKnowledgeImport(
            @Valid @RequestBody KnowledgeImportRequest request) {
        return forwardEnterprise("POST", "/knowledge/imports", null, payloads.knowledgeImport(request));
    }

    @GetMapping("/knowledge/imports/{jobId}")
    @PreAuthorize("hasAuthority('agent:knowledge:manage')")
    public ResponseEntity<ApiResponse<Object>> knowledgeImportStatus(
            @PathVariable @NotBlank @Pattern(regexp = "[a-f0-9]{32}") String jobId) {
        return forwardEnterprise("GET", "/knowledge/imports/" + jobId, null, null);
    }

    @GetMapping("/knowledge/search")
    @PreAuthorize("hasAuthority('agent:knowledge:search')")
    public ResponseEntity<ApiResponse<Object>> searchKnowledge(
            @RequestParam @NotBlank @Size(max = 500) String query,
            @RequestParam(defaultValue = "5") int topK) {
        if (topK < 1 || topK > 20) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid knowledge search");
        }
        String encoded = java.net.URLEncoder.encode(query, java.nio.charset.StandardCharsets.UTF_8);
        return forwardEnterprise("GET", "/knowledge/search", "query=" + encoded + "&top_k=" + topK, null);
    }

    @DeleteMapping("/knowledge/documents/{documentId}/{version}")
    @PreAuthorize("hasAuthority('agent:knowledge:delete')")
    @AuditLog(operation = "删除 Agent 知识文档", businessType = "AGENT_KNOWLEDGE", riskLevel = 3,
            recordParams = false, recordResult = false)
    public ResponseEntity<ApiResponse<Object>> deleteKnowledge(
            @PathVariable @NotBlank @Size(max = 128) @Pattern(regexp = AgentPatterns.DOCUMENT_ID) String documentId,
            @PathVariable @NotBlank @Size(max = 128) @Pattern(regexp = AgentPatterns.DOCUMENT_ID) String version) {
        return forwardEnterprise("DELETE", "/knowledge/documents/" + documentId + "/" + version, null, null);
    }

    @PostMapping("/approvals/{approvalId}/decision")
    @PreAuthorize("hasAuthority('agent:approval:enterprise-decide')")
    @AuditLog(operation = "决策企业 Agent 审批", businessType = "AGENT_APPROVAL", riskLevel = 3,
            recordParams = false, recordResult = false)
    public ResponseEntity<ApiResponse<Object>> decide(
            @PathVariable @NotBlank @Size(max = 128) @Pattern(regexp = AgentPatterns.SAFE_ID) String approvalId,
            @Valid @RequestBody ApprovalDecisionRequest request) {
        AgentIdentity identity = AgentIdentityResolver.current();
        RuntimeResponse response = client.enterprise("POST", "/approval/" + approvalId + "/decide", null,
                Map.of("decision", request.decision(), "approver", identity.userId(),
                        "tenant_id", identity.tenantId()), identity);
        taskTracker.recordDecision(identity, approvalId, request.decision(), response);
        return operations.forward(response);
    }

    @PostMapping("/chat/{taskId}/resume")
    @PreAuthorize("hasAuthority('agent:approval:enterprise-resume')")
    @AuditLog(operation = "恢复企业 Agent 审批任务", businessType = "AGENT_APPROVAL", riskLevel = 3,
            recordParams = false, recordResult = false)
    public ResponseEntity<ApiResponse<Object>> resume(
            @PathVariable @NotBlank @Size(max = 128) @Pattern(regexp = AgentPatterns.SAFE_ID) String taskId) {
        AgentIdentity identity = AgentIdentityResolver.current();
        RuntimeResponse response = client.enterprise("POST", "/chat/" + taskId + "/resume", null,
                Map.of("tenant_id", identity.tenantId()), identity);
        taskTracker.recordResume(identity, taskId, response);
        return operations.forward(response);
    }

    @GetMapping("/browser/tasks")
    @PreAuthorize("hasAuthority('agent:browser:tasks:list')")
    public ResponseEntity<ApiResponse<Object>> browserTasks(
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "20") int limit,
            @RequestParam(defaultValue = "0") int offset) {
        if (status != null && !AgentTaskStatuses.BROWSER.contains(status)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unsupported browser task status");
        }
        PageRequest page = new PageRequest(limit, offset);
        StringBuilder query = new StringBuilder("limit=").append(page.limit()).append("&offset=").append(page.offset());
        if (status != null) {
            query.append("&status=").append(status);
        }
        AgentIdentity identity = AgentIdentityResolver.current();
        RuntimeResponse response = client.browser("GET", "/api/v1/browser/tasks", query.toString(), null, identity);
        taskTracker.recordBrowserList(identity, response);
        return operations.forward(response);
    }

    @PostMapping("/browser/tasks")
    @PreAuthorize("hasAuthority('agent:browser:tasks:create')")
    @AuditLog(operation = "创建浏览器自动化任务", businessType = "BROWSER_AGENT", riskLevel = 3,
            recordParams = false, recordResult = false)
    public ResponseEntity<ApiResponse<Object>> createBrowserTask(
            @Valid @RequestBody BrowserTaskRequest request,
            @RequestHeader(value = HttpHeaderConstants.IDEMPOTENCY_KEY, required = false) String idempotencyKey) {
        AgentIdentity identity = AgentIdentityResolver.current()
                .withIdempotencyKey(IdempotencyKey.of(idempotencyKey).value());
        RuntimeResponse response = client.browser("POST", "/api/v1/browser/tasks", null,
                payloads.browserTask(request, identity), identity);
        taskTracker.recordBrowserCreation(identity, request, response);
        return response.isSuccess()
                ? ResponseEntity.status(response.status()).body(ApiResponse.success(operations.json(response.body())))
                : operations.forward(response);
    }

    @GetMapping("/browser/tasks/{taskId}")
    @PreAuthorize("hasAuthority('agent:browser:tasks:get')")
    public ResponseEntity<ApiResponse<Object>> browserTask(
            @PathVariable @NotBlank @Size(max = 128) @Pattern(regexp = AgentPatterns.SAFE_ID) String taskId) {
        return forwardBrowser("GET", "/api/v1/browser/tasks/" + taskId, null, null);
    }

    @GetMapping("/browser/tasks/{taskId}/steps")
    @PreAuthorize("hasAuthority('agent:browser:tasks:steps')")
    public ResponseEntity<ApiResponse<Object>> browserSteps(
            @PathVariable @NotBlank @Size(max = 128) @Pattern(regexp = AgentPatterns.SAFE_ID) String taskId) {
        return forwardBrowser("GET", "/api/v1/browser/tasks/" + taskId + "/steps", null, null);
    }

    @PostMapping("/browser/tasks/{taskId}/approve")
    @PreAuthorize("hasAuthority('agent:browser:approve')")
    @AuditLog(operation = "批准浏览器自动化步骤", businessType = "BROWSER_AGENT_APPROVAL", riskLevel = 3,
            recordParams = false, recordResult = false)
    public ResponseEntity<ApiResponse<Object>> approveBrowserTask(
            @PathVariable @NotBlank @Size(max = 128) @Pattern(regexp = AgentPatterns.SAFE_ID) String taskId) {
        return browserDecision(taskId, "approve");
    }

    @PostMapping("/browser/tasks/{taskId}/reject")
    @PreAuthorize("hasAuthority('agent:browser:reject')")
    @AuditLog(operation = "驳回浏览器自动化步骤", businessType = "BROWSER_AGENT_APPROVAL", riskLevel = 3,
            recordParams = false, recordResult = false)
    public ResponseEntity<ApiResponse<Object>> rejectBrowserTask(
            @PathVariable @NotBlank @Size(max = 128) @Pattern(regexp = AgentPatterns.SAFE_ID) String taskId) {
        return browserDecision(taskId, "reject");
    }

    @PostMapping("/browser/tasks/{taskId}/cancel")
    @PreAuthorize("hasAuthority('agent:browser:cancel')")
    @AuditLog(operation = "取消浏览器自动化任务", businessType = "BROWSER_AGENT", riskLevel = 3,
            recordParams = false, recordResult = false)
    public ResponseEntity<ApiResponse<Object>> cancelBrowserTask(
            @PathVariable @NotBlank @Size(max = 128) @Pattern(regexp = AgentPatterns.SAFE_ID) String taskId) {
        AgentIdentity identity = AgentIdentityResolver.current();
        RuntimeResponse response = client.browser("POST", "/api/v1/browser/tasks/" + taskId + "/cancel",
                null, Map.of("actor", identity.userId()), identity);
        taskTracker.recordBrowserAction(identity, taskId, response);
        return operations.forward(response);
    }

    private ResponseEntity<ApiResponse<Object>> browserDecision(String taskId, String action) {
        AgentIdentity identity = AgentIdentityResolver.current();
        RuntimeResponse response = client.browser("POST", "/api/v1/browser/tasks/" + taskId + "/" + action,
                null, Map.of("actor", identity.userId()), identity);
        taskTracker.recordBrowserAction(identity, taskId, response);
        return operations.forward(response);
    }

    private ResponseEntity<ApiResponse<Object>> forwardEnterprise(String method, String path,
                                                                  String query, Object body) {
        return operations.forward(client.enterprise(method, path, query, body, AgentIdentityResolver.current()));
    }

    private ResponseEntity<ApiResponse<Object>> forwardBrowser(String method, String path,
                                                               String query, Object body) {
        return operations.forward(client.browser(method, path, query, body, AgentIdentityResolver.current()));
    }
}
