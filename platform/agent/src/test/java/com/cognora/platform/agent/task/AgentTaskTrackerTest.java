package com.cognora.platform.agent.task;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import com.cognora.platform.agent.client.AgentRuntimeClient.RuntimeResponse;
import com.cognora.platform.agent.dto.AgentIdentity;
import com.cognora.platform.agent.exception.RuntimeCallException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AgentTaskTrackerTest {

    private static final UUID TENANT_ID = UUID.fromString("019a0aee-0000-7000-8000-000000000002");
    private static final UUID USER_ID = UUID.fromString("019a0aee-0000-7000-8000-000000000003");

    private final AgentTaskCenter taskCenter = mock(AgentTaskCenter.class);
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final AgentIdentity identity = new AgentIdentity(TENANT_ID.toString(), USER_ID.toString(), "manager");
    private final AgentTaskRecord task = new AgentTaskRecord(UUID.randomUUID(), TENANT_ID, USER_ID,
            "ENTERPRISE", "external-1", "RUNNING", "hello", null, null,
            objectMapper.createObjectNode(), Instant.now(), Instant.now());

    private AgentTaskTracker tracker() {
        @SuppressWarnings("unchecked")
        ObjectProvider<AgentTaskCenter> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(taskCenter);
        return new AgentTaskTracker(provider, objectMapper);
    }

    private AgentTaskTracker trackerWithoutTaskCenter() {
        @SuppressWarnings("unchecked")
        ObjectProvider<AgentTaskCenter> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(null);
        return new AgentTaskTracker(provider, objectMapper);
    }

    @Test
    void successfulCallCompletesTask() {
        when(taskCenter.start(any(), eq("ENTERPRISE"), eq("hello"), any())).thenReturn(task);
        RuntimeResponse response = new RuntimeResponse(200, objectMapper.createObjectNode().put("status", "done"));

        RuntimeResponse actual = tracker().track(identity, "ENTERPRISE", "hello",
                objectMapper.createObjectNode(), started -> response);

        assertSame(response, actual);
        verify(taskCenter).complete(task, response);
        verify(taskCenter, never()).fail(any(), any());
    }

    @Test
    void failedResponseFailsTaskEvenWhenBodyClaimsDone() {
        when(taskCenter.start(any(), eq("ENTERPRISE"), eq("hello"), any())).thenReturn(task);
        RuntimeResponse response = new RuntimeResponse(500,
                objectMapper.createObjectNode().put("status", "done").put("message", "runtime exploded"));

        tracker().track(identity, "ENTERPRISE", "hello", objectMapper.createObjectNode(), started -> response);

        verify(taskCenter).fail(task, "runtime exploded");
        verify(taskCenter, never()).complete(any(), any());
    }

    @Test
    void unknownRuntimeStatusKeepsTaskRunningForRefresh() {
        when(taskCenter.start(any(), eq("ENTERPRISE"), eq("hello"), any())).thenReturn(task);
        RuntimeCallException error = new RuntimeCallException("timeout", Duration.ofSeconds(1), null, true);
        AgentTaskTracker tracker = tracker();

        RuntimeCallException thrown = assertThrows(RuntimeCallException.class,
                () -> tracker.track(identity, "ENTERPRISE", "hello", objectMapper.createObjectNode(),
                        started -> { throw error; }));

        assertSame(error, thrown);
        verify(taskCenter).runtimeUnknown(task);
        verify(taskCenter, never()).fail(any(), any());
    }

    @Test
    void knownRuntimeFailureMarksTaskFailedAndRethrows() {
        when(taskCenter.start(any(), eq("ENTERPRISE"), eq("hello"), any())).thenReturn(task);
        RuntimeCallException error = new RuntimeCallException("connection refused", Duration.ofSeconds(1), null);
        AgentTaskTracker tracker = tracker();

        assertThrows(RuntimeCallException.class,
                () -> tracker.track(identity, "ENTERPRISE", "hello", objectMapper.createObjectNode(),
                        started -> { throw error; }));

        verify(taskCenter).fail(task, "connection refused");
    }

    @Test
    void unexpectedFailureMarksTaskFailedAndRethrows() {
        when(taskCenter.start(any(), eq("ENTERPRISE"), eq("hello"), any())).thenReturn(task);
        IllegalStateException error = new IllegalStateException("boom");
        AgentTaskTracker tracker = tracker();

        assertThrows(IllegalStateException.class,
                () -> tracker.track(identity, "ENTERPRISE", "hello", objectMapper.createObjectNode(),
                        started -> { throw error; }));

        verify(taskCenter).fail(task, "boom");
    }

    @Test
    void taskBookkeepingFailureDoesNotMaskRuntimeError() {
        when(taskCenter.start(any(), eq("ENTERPRISE"), eq("hello"), any())).thenReturn(task);
        doThrow(new IllegalStateException("task store down")).when(taskCenter).fail(eq(task), anyString());
        RuntimeCallException error = new RuntimeCallException("runtime down", Duration.ofSeconds(1), null);
        AgentTaskTracker tracker = tracker();

        RuntimeCallException thrown = assertThrows(RuntimeCallException.class,
                () -> tracker.track(identity, "ENTERPRISE", "hello", objectMapper.createObjectNode(),
                        started -> { throw error; }));

        assertSame(error, thrown);
        assertEquals(1, thrown.getSuppressed().length);
        assertEquals("task store down", thrown.getSuppressed()[0].getMessage());
    }

    @Test
    void asyncSuccessAttachesRuntimeTaskWithoutCompleting() {
        when(taskCenter.start(any(), eq("ENTERPRISE"), eq("hello"), any())).thenReturn(task);
        RuntimeResponse response = new RuntimeResponse(200, objectMapper.createObjectNode().put("task_id", "runtime-1"));
        AgentTaskTracker tracker = tracker();

        AgentTaskTracker.AsyncExecution execution = tracker.trackAsync(identity, "hello",
                objectMapper.createObjectNode(), started -> response);

        assertSame(task, execution.task());
        assertSame(response, execution.response());
        verify(taskCenter).attachRuntimeTask(identity, "external-1", "runtime-1");
        verify(taskCenter, never()).complete(any(), any());
    }

    @Test
    void asyncFailureResponseMarksTaskFailed() {
        when(taskCenter.start(any(), eq("ENTERPRISE"), eq("hello"), any())).thenReturn(task);
        RuntimeResponse response = new RuntimeResponse(503,
                objectMapper.createObjectNode().put("message", "runtime unavailable"));
        AgentTaskTracker tracker = tracker();

        tracker.trackAsync(identity, "hello", objectMapper.createObjectNode(), started -> response);

        verify(taskCenter).fail(task, "runtime unavailable");
    }

    @Test
    void trackerIsInertWhenTaskCenterIsDisabled() {
        RuntimeResponse response = new RuntimeResponse(200, objectMapper.createObjectNode());

        RuntimeResponse actual = trackerWithoutTaskCenter().track(identity, "ENTERPRISE", "hello",
                objectMapper.createObjectNode(), started -> {
                    assertNull(started);
                    return response;
                });

        assertSame(response, actual);
    }
}
