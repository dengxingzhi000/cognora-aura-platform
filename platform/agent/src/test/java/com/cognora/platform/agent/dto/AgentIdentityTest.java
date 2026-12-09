package com.cognora.platform.agent.dto;

import java.util.UUID;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class AgentIdentityTest {

    private static final UUID TENANT_ID = UUID.fromString("019a0aee-0000-7000-8000-000000000002");
    private static final UUID USER_ID = UUID.fromString("019a0aee-0000-7000-8000-000000000003");

    @Test
    void exposesParsedTenantAndUserIds() {
        AgentIdentity identity = new AgentIdentity(TENANT_ID.toString(), USER_ID.toString(), "manager");

        assertEquals(TENANT_ID, identity.tenantUuid());
        assertEquals(USER_ID, identity.userUuid());
    }

    @Test
    void rejectsMalformedIdentifiers() {
        AgentIdentity identity = new AgentIdentity("not-a-uuid", USER_ID.toString(), "manager");

        assertThrows(IllegalArgumentException.class, identity::tenantUuid);
    }
}
