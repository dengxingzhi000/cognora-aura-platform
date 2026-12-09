package com.cognora.platform.agent.dto;

import com.cognora.platform.agent.task.AgentTaskRecord;
import com.cognora.platform.agent.task.AgentTaskStatuses;
import com.cognora.platform.agent.task.AgentTaskTypes;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.JsonNode;

/**
 * API projection of a task-center record for the unified task and approval screens.
 */
public record AgentTaskView(
        String id,
        String tenantId,
        String userId,
        String agentType,
        String externalTaskId,
        String status,
        String title,
        String summary,
        String approvalId,
        JsonNode payload,
        String createdAt,
        String updatedAt,
        boolean canDecide,
        boolean canResume,
        @JsonInclude(JsonInclude.Include.NON_NULL) Object runtime
) {
    public static AgentTaskView of(AgentTaskRecord task, AgentIdentity identity) {
        return new AgentTaskView(
                task.id().toString(),
                task.tenantId().toString(),
                task.userId().toString(),
                task.agentType(),
                task.externalTaskId(),
                task.status(),
                task.title(),
                task.summary(),
                task.approvalId(),
                task.payload(),
                task.createdAt().toString(),
                task.updatedAt().toString(),
                AgentTaskStatuses.WAITING_APPROVAL.equals(task.status())
                        && !task.userId().toString().equals(identity.userId()),
                AgentTaskStatuses.APPROVED.equals(task.status())
                        && AgentTaskTypes.ENTERPRISE.equals(task.agentType())
                        && task.userId().toString().equals(identity.userId()),
                null);
    }

    public AgentTaskView withRuntime(Object runtime) {
        return new AgentTaskView(id, tenantId, userId, agentType, externalTaskId, status, title, summary,
                approvalId, payload, createdAt, updatedAt, canDecide, canResume, runtime);
    }
}
