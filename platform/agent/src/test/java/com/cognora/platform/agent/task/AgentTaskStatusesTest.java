package com.cognora.platform.agent.task;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AgentTaskStatusesTest {

    @Test
    void normalizesRuntimeVocabulary() {
        assertEquals(AgentTaskStatuses.COMPLETED, AgentTaskStatuses.normalize("done"));
        assertEquals(AgentTaskStatuses.COMPLETED, AgentTaskStatuses.normalize("SUCCEEDED"));
        assertEquals(AgentTaskStatuses.COMPLETED, AgentTaskStatuses.normalize("ok"));
        assertEquals(AgentTaskStatuses.WAITING_APPROVAL, AgentTaskStatuses.normalize("paused"));
        assertEquals(AgentTaskStatuses.WAITING_APPROVAL, AgentTaskStatuses.normalize("awaiting_approval"));
        assertEquals(AgentTaskStatuses.PENDING, AgentTaskStatuses.normalize("queued"));
    }

    @Test
    void keepsKnownStatusesCaseInsensitively() {
        for (String status : AgentTaskStatuses.ALL) {
            assertEquals(status, AgentTaskStatuses.normalize(status.toLowerCase()));
            assertEquals(status, AgentTaskStatuses.normalize(" " + status + " "));
        }
    }

    @Test
    void defaultsUnknownOrMissingStatusToFailed() {
        assertEquals(AgentTaskStatuses.FAILED, AgentTaskStatuses.normalize(null));
        assertEquals(AgentTaskStatuses.FAILED, AgentTaskStatuses.normalize("nonsense"));
    }

    @Test
    void browserStatusesAreAKnownSubset() {
        assertTrue(AgentTaskStatuses.ALL.containsAll(AgentTaskStatuses.BROWSER));
        assertTrue(AgentTaskStatuses.BROWSER.contains(AgentTaskStatuses.WAITING_APPROVAL));
    }

    @Test
    void refreshableEnterpriseStatusesAreNonTerminal() {
        assertEquals(java.util.List.of(AgentTaskStatuses.RUNNING, AgentTaskStatuses.WAITING_APPROVAL,
                AgentTaskStatuses.APPROVED), AgentTaskStatuses.REFRESHABLE_ENTERPRISE);
    }
}
