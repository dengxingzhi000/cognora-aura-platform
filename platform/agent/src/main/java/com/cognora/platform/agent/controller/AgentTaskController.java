package com.cognora.platform.agent.controller;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.cognora.platform.agent.client.AgentRuntimeClient;
import com.cognora.platform.agent.dto.AgentIdentity;
import com.cognora.platform.agent.dto.AgentTaskView;
import com.cognora.platform.agent.dto.DecisionRequest;
import com.cognora.platform.agent.identity.AgentIdentityResolver;
import com.cognora.platform.agent.request.PageRequest;
import com.cognora.platform.agent.task.AgentTaskCenter;
import com.cognora.platform.agent.task.AgentTaskRecord;
import com.cognora.platform.agent.task.AgentTaskStatuses;
import com.cognora.platform.agent.task.AgentTaskTypes;
import com.cognora.platform.common.log.annotation.AuditLog;
import com.cognora.platform.common.response.ApiResponse;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/agent")
@RequiredArgsConstructor
public class AgentTaskController {

    private final ObjectProvider<AgentTaskCenter> taskCenterProvider;
    private final AgentRuntimeClient client;
    private final ObjectMapper objectMapper;

    @GetMapping("/tasks")
    @PreAuthorize("hasAuthority('agent:tasks:list')")
    public ApiResponse<Map<String, Object>> tasks(
            @RequestParam(required = false) String agentType,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "20") int limit,
            @RequestParam(defaultValue = "0") int offset) {
        PageRequest page = new PageRequest(limit, offset);
        AgentTaskCenter center = taskCenter();
        AgentIdentity identity = AgentIdentityResolver.current();
        if (agentType == null || AgentTaskTypes.BROWSER.equals(agentType)) {
            center.syncBrowserTasks(identity);
        }
        if (agentType == null || AgentTaskTypes.ENTERPRISE.equals(agentType)) {
            center.syncEnterpriseTasks(identity);
        }
        List<AgentTaskRecord> records;
        long total;
        try {
            records = center.list(identity.tenantUuid(), agentType, status, page.limit(), page.offset());
            total = center.count(identity.tenantUuid(), agentType, status);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage());
        }
        return ApiResponse.success(Map.of(
                "records", records.stream().map(task -> AgentTaskView.of(task, identity)).toList(),
                "total", total,
                "limit", page.limit(),
                "offset", page.offset()));
    }

    @GetMapping("/approvals")
    @PreAuthorize("hasAuthority('agent:approvals:list')")
    public ApiResponse<Map<String, Object>> approvals(
            @RequestParam(defaultValue = "20") int limit,
            @RequestParam(defaultValue = "0") int offset) {
        PageRequest page = new PageRequest(limit, offset);
        AgentTaskCenter center = taskCenter();
        AgentIdentity identity = AgentIdentityResolver.current();
        center.syncBrowserTasks(identity);
        center.syncEnterpriseTasks(identity);
        List<AgentTaskRecord> records = center.approvals(identity.tenantUuid(), page.limit(), page.offset());
        long total = center.approvalCount(identity.tenantUuid());
        return ApiResponse.success(Map.of(
                "records", records.stream().map(task -> AgentTaskView.of(task, identity)).toList(),
                "total", total,
                "limit", page.limit(),
                "offset", page.offset()));
    }

    @GetMapping("/tasks/{taskId}")
    @PreAuthorize("hasAuthority('agent:tasks:get')")
    public ApiResponse<AgentTaskView> task(
            @PathVariable @Size(max = 128) String taskId) {
        AgentTaskCenter center = taskCenter();
        AgentIdentity identity = AgentIdentityResolver.current();
        AgentTaskRecord task = center.find(identity.tenantUuid(), parseUuid(taskId));
        if (task == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Task not found");
        }
        AgentTaskView view = AgentTaskView.of(task, identity);
        if (AgentTaskTypes.BROWSER.equals(task.agentType())) {
            var response = client.browser("GET", "/api/v1/browser/tasks/" + task.externalTaskId(), null, null, identity);
            if (response.isSuccess()) {
                view = view.withRuntime(objectMapper.convertValue(response.body(), Object.class));
            }
        } else if (AgentTaskTypes.ENTERPRISE.equals(task.agentType())
                && AgentTaskStatuses.REFRESHABLE_ENTERPRISE.contains(task.status())) {
            AgentTaskRecord refreshed = center.refreshEnterprise(identity, task);
            if (refreshed != task) {
                view = AgentTaskView.of(refreshed, identity);
            }
        }
        return ApiResponse.success(view);
    }

    @PostMapping("/tasks/{taskId}/decision")
    @PreAuthorize("hasAuthority('agent:tasks:decide')")
    @AuditLog(operation = "决策 Agent 统一任务审批", businessType = "AGENT_TASK_APPROVAL", riskLevel = 3,
            recordParams = false, recordResult = false)
    public ApiResponse<AgentTaskView> decide(
            @PathVariable @Size(max = 128) String taskId,
            @Valid @RequestBody DecisionRequest request) {
        AgentTaskCenter center = taskCenter();
        AgentIdentity identity = AgentIdentityResolver.current();
        AgentTaskRecord task = requireTask(center, identity, taskId);
        try {
            return ApiResponse.success(AgentTaskView.of(center.decide(identity, task, request.decision()), identity));
        } catch (IllegalArgumentException | IllegalStateException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, e.getMessage());
        }
    }

    @PostMapping("/tasks/{taskId}/resume")
    @PreAuthorize("hasAuthority('agent:tasks:resume')")
    @AuditLog(operation = "恢复 Agent 统一任务", businessType = "AGENT_TASK_APPROVAL", riskLevel = 3,
            recordParams = false, recordResult = false)
    public ApiResponse<AgentTaskView> resume(
            @PathVariable @Size(max = 128) String taskId) {
        AgentTaskCenter center = taskCenter();
        AgentIdentity identity = AgentIdentityResolver.current();
        AgentTaskRecord task = requireTask(center, identity, taskId);
        try {
            return ApiResponse.success(AgentTaskView.of(center.resume(identity, task), identity));
        } catch (IllegalArgumentException | IllegalStateException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, e.getMessage());
        }
    }

    @PostMapping("/tasks/{taskId}/cancel")
    @PreAuthorize("hasAuthority('agent:tasks:cancel')")
    @AuditLog(operation = "取消 Agent 统一任务", businessType = "AGENT_TASK", riskLevel = 3,
            recordParams = false, recordResult = false)
    public ApiResponse<AgentTaskView> cancel(
            @PathVariable @Size(max = 128) String taskId) {
        AgentTaskCenter center = taskCenter();
        AgentIdentity identity = AgentIdentityResolver.current();
        AgentTaskRecord task = requireTask(center, identity, taskId);
        try {
            return ApiResponse.success(AgentTaskView.of(center.cancel(identity, task), identity));
        } catch (IllegalArgumentException | IllegalStateException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, e.getMessage());
        }
    }

    private AgentTaskRecord requireTask(AgentTaskCenter center, AgentIdentity identity, String taskId) {
        AgentTaskRecord task = center.find(identity.tenantUuid(), parseUuid(taskId));
        if (task == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Task not found");
        }
        return task;
    }

    private AgentTaskCenter taskCenter() {
        AgentTaskCenter center = taskCenterProvider.getIfAvailable();
        if (center == null) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Agent task center is disabled");
        }
        return center;
    }

    private UUID parseUuid(String value) {
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid task id");
        }
    }
}
