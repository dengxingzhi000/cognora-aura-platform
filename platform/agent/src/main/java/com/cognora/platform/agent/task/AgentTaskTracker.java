package com.cognora.platform.agent.task;

import java.util.Map;
import java.util.function.Function;

import com.cognora.platform.agent.client.AgentRuntimeClient.RuntimeResponse;
import com.cognora.platform.agent.dto.AgentIdentity;
import com.cognora.platform.agent.dto.BrowserTaskRequest;
import com.cognora.platform.agent.exception.RuntimeCallException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/**
 * Keeps the task-center projection in step with agent-runtime calls.
 *
 * <p>The projection is a durable snapshot for the task/approval screens, so its bookkeeping must
 * never mask the real runtime failure: settlement errors are attached as suppressed exceptions.
 * A call whose outcome is unknown (connection reset, timeout after send) leaves the task RUNNING
 * with an {@code UNKNOWN} sync marker instead of guessing FAILED.
 */
@Component
@RequiredArgsConstructor
public class AgentTaskTracker {

    private final ObjectProvider<AgentTaskCenter> taskCenterProvider;
    private final ObjectMapper objectMapper;

    public RuntimeResponse track(AgentIdentity identity, String agentType, String title, JsonNode taskPayload,
                                 Function<AgentTaskRecord, RuntimeResponse> call) {
        AgentTaskCenter center = taskCenter();
        AgentTaskRecord task = start(center, identity, agentType, title, taskPayload);
        RuntimeResponse response;
        try {
            response = call.apply(task);
        } catch (RuntimeCallException e) {
            settleFailure(center, task, e);
            throw e;
        } catch (RuntimeException e) {
            settleFailure(center, task, e);
            throw e;
        }
        if (center != null && task != null) {
            if (response.isSuccess()) {
                center.complete(task, response);
            } else {
                center.fail(task, runtimeMessage(response));
            }
        }
        return response;
    }

    public AsyncExecution trackAsync(AgentIdentity identity, String title, JsonNode taskPayload,
                                     Function<AgentTaskRecord, RuntimeResponse> call) {
        AgentTaskCenter center = taskCenter();
        AgentTaskRecord task = start(center, identity, AgentTaskTypes.ENTERPRISE, title, taskPayload);
        RuntimeResponse response;
        try {
            response = call.apply(task);
        } catch (RuntimeCallException e) {
            settleFailure(center, task, e);
            throw e;
        } catch (RuntimeException e) {
            settleFailure(center, task, e);
            throw e;
        }
        if (center != null && task != null) {
            if (response.isSuccess()) {
                if (response.body().isObject()) {
                    center.attachRuntimeTask(identity, task.externalTaskId(),
                            response.body().path("task_id").asText());
                }
            } else {
                center.fail(task, runtimeMessage(response));
            }
        }
        return new AsyncExecution(task, response);
    }

    public void recordStatusLookup(AgentIdentity identity, RuntimeResponse response) {
        AgentTaskCenter center = taskCenter();
        if (center == null || !response.isSuccess() || !response.body().isObject()) {
            return;
        }
        String externalTaskId = response.body().path("external_task_id").asText("");
        AgentTaskRecord task = center.findByExternalId(identity, AgentTaskTypes.ENTERPRISE, externalTaskId);
        if (task == null) {
            return;
        }
        String status = response.body().path("status").asText();
        if ("done".equals(status)) {
            center.complete(task, response);
        } else if ("failed".equals(status)) {
            center.fail(task, response.body().path("error").asText("async task failed"));
        }
    }

    public void recordStatusLookupFailure(AgentIdentity identity, String externalTaskId, RuntimeCallException error) {
        if (!error.isStatusUnknown()) {
            return;
        }
        AgentTaskCenter center = taskCenter();
        if (center == null) {
            return;
        }
        AgentTaskRecord task = center.findByExternalId(identity, AgentTaskTypes.ENTERPRISE, externalTaskId);
        if (task != null) {
            center.runtimeUnknown(task);
        }
    }

    public void recordDecision(AgentIdentity identity, String approvalId, String decision, RuntimeResponse response) {
        AgentTaskCenter center = taskCenter();
        if (center == null || !response.isSuccess()) {
            return;
        }
        center.updateEnterpriseDecision(identity, approvalId,
                "approve".equals(decision) ? AgentTaskStatuses.APPROVED : AgentTaskStatuses.CANCELLED, response.body());
    }

    public void recordResume(AgentIdentity identity, String externalTaskId, RuntimeResponse response) {
        AgentTaskCenter center = taskCenter();
        if (center == null || !response.isSuccess()) {
            return;
        }
        AgentTaskRecord task = center.findByExternalId(identity, AgentTaskTypes.ENTERPRISE, externalTaskId);
        if (task != null) {
            center.complete(task, response);
        }
    }

    public void recordBrowserList(AgentIdentity identity, RuntimeResponse response) {
        AgentTaskCenter center = taskCenter();
        if (center == null || !response.isSuccess()) {
            return;
        }
        for (JsonNode browserTask : response.body().path("records")) {
            center.recordBrowserTask(identity, browserTask);
        }
    }

    public void recordBrowserAction(AgentIdentity identity, String taskId, RuntimeResponse response) {
        AgentTaskCenter center = taskCenter();
        if (center == null || !response.isSuccess() || response.status() == 202) {
            return;
        }
        ObjectNode summary = response.body().isObject()
                ? ((ObjectNode) response.body()).deepCopy()
                : objectMapper.createObjectNode();
        summary.put("taskId", taskId);
        summary.put("status", response.body().path("status").asText(AgentTaskStatuses.RUNNING));
        center.recordBrowserTask(identity, summary);
    }

    public void recordBrowserCreation(AgentIdentity identity, BrowserTaskRequest request, RuntimeResponse response) {
        AgentTaskCenter center = taskCenter();
        if (center == null || !response.isSuccess()) {
            return;
        }
        ObjectNode summary = response.body().isObject()
                ? ((ObjectNode) response.body()).deepCopy()
                : objectMapper.createObjectNode();
        summary.put("taskType", request.taskType());
        summary.set("target", objectMapper.valueToTree(Map.of(
                "system", request.target().system(), "url", request.target().url())));
        center.recordBrowserTask(identity, summary);
    }

    private AgentTaskRecord start(AgentTaskCenter center, AgentIdentity identity, String agentType,
                                  String title, JsonNode taskPayload) {
        return center == null ? null : center.start(identity, agentType, title, taskPayload);
    }

    private void settleFailure(AgentTaskCenter center, AgentTaskRecord task, RuntimeException cause) {
        if (center == null || task == null) {
            return;
        }
        try {
            if (cause instanceof RuntimeCallException runtimeError && runtimeError.isStatusUnknown()) {
                center.runtimeUnknown(task);
            } else {
                center.fail(task, cause.getMessage());
            }
        } catch (RuntimeException bookkeepingFailure) {
            cause.addSuppressed(bookkeepingFailure);
        }
    }

    private String runtimeMessage(RuntimeResponse response) {
        String message = response.body().path("message").asText("");
        if (message.isBlank()) {
            message = response.body().path("error").asText("");
        }
        return message.isBlank() ? "Agent runtime rejected the request" : message;
    }

    private AgentTaskCenter taskCenter() {
        return taskCenterProvider == null ? null : taskCenterProvider.getIfAvailable();
    }

    public record AsyncExecution(AgentTaskRecord task, RuntimeResponse response) {
    }
}
