package com.cognora.platform.agent.dto;

import java.time.Instant;
import java.util.UUID;

import com.cognora.platform.agent.task.AgentTaskRecord;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AgentTaskViewTest {

    private static final UUID TENANT_ID = UUID.fromString("019a0aee-0000-7000-8000-000000000002");
    private static final UUID USER_ID = UUID.fromString("019a0aee-0000-7000-8000-000000000003");
    private static final UUID OTHER_USER_ID = UUID.fromString("019a0aee-0000-7000-8000-000000000004");

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final AgentIdentity identity = new AgentIdentity(TENANT_ID.toString(), USER_ID.toString(), "manager");

    @Test
    void mapsRecordFieldsAndPayload() {
        AgentTaskRecord task = task(OTHER_USER_ID, "ENTERPRISE", "WAITING_APPROVAL", "approval-1");

        AgentTaskView view = AgentTaskView.of(task, identity);

        assertEquals(task.id().toString(), view.id());
        assertEquals(TENANT_ID.toString(), view.tenantId());
        assertEquals("ENTERPRISE", view.agentType());
        assertEquals("runtime-1", view.externalTaskId());
        assertEquals("WAITING_APPROVAL", view.status());
        assertEquals("approval-1", view.approvalId());
        assertEquals("value", view.payload().path("key").asText());
        assertEquals(task.createdAt().toString(), view.createdAt());
        assertNull(view.runtime());
    }

    @Test
    void ownerCannotDecideOwnApproval() {
        assertFalse(AgentTaskView.of(task(USER_ID, "ENTERPRISE", "WAITING_APPROVAL", "approval-1"), identity).canDecide());
        assertFalse(AgentTaskView.of(task(OTHER_USER_ID, "ENTERPRISE", "RUNNING", null), identity).canDecide());
    }

    @Test
    void otherUserCanDecideWaitingApproval() {
        assertTrue(AgentTaskView.of(task(OTHER_USER_ID, "ENTERPRISE", "WAITING_APPROVAL", "approval-1"), identity)
                .canDecide());
    }

    @Test
    void onlyOwnerCanResumeApprovedEnterpriseTask() {
        assertTrue(AgentTaskView.of(task(USER_ID, "ENTERPRISE", "APPROVED", null), identity).canResume());
        assertFalse(AgentTaskView.of(task(OTHER_USER_ID, "ENTERPRISE", "APPROVED", null), identity).canResume());
        assertFalse(AgentTaskView.of(task(USER_ID, "BROWSER", "APPROVED", null), identity).canResume());
        assertFalse(AgentTaskView.of(task(USER_ID, "ENTERPRISE", "RUNNING", null), identity).canResume());
    }

    @Test
    void runtimeDetailIsAttachedToACopy() {
        AgentTaskView view = AgentTaskView.of(task(OTHER_USER_ID, "BROWSER", "RUNNING", null), identity)
                .withRuntime(java.util.Map.of("steps", 3));

        assertEquals(java.util.Map.of("steps", 3), view.runtime());
        assertEquals("BROWSER", view.agentType());
    }

    private AgentTaskRecord task(UUID userId, String agentType, String status, String approvalId) {
        return new AgentTaskRecord(UUID.randomUUID(), TENANT_ID, userId, agentType, "runtime-1", status,
                "Inventory review", "summary", approvalId,
                objectMapper.createObjectNode().put("key", "value"), Instant.parse("2026-01-01T00:00:00Z"),
                Instant.parse("2026-01-01T00:01:00Z"));
    }
}
