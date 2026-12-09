package com.cognora.platform.agent.runtime;

import java.util.List;
import java.util.Map;

import com.cognora.platform.agent.client.AgentRuntimeClient.RuntimeResponse;
import com.cognora.platform.agent.exception.RuntimeProxyException;
import com.cognora.platform.common.response.ApiResponse;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class AgentRuntimeOperationsTest {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final AgentRuntimeOperations operations = new AgentRuntimeOperations(objectMapper);

    @Test
    void forwardsSuccessWithRuntimeStatus() {
        RuntimeResponse response = new RuntimeResponse(201, objectMapper.createObjectNode().put("taskId", "task-1"));

        ResponseEntity<ApiResponse<Object>> entity = operations.forward(response);

        assertEquals(201, entity.getStatusCode().value());
        assertEquals(200, entity.getBody().code());
        assertEquals("task-1", ((Map<?, ?>) entity.getBody().data()).get("taskId"));
    }

    @Test
    void preservesContractErrorsFromRuntime() {
        for (int status : List.of(400, 404, 409, 413, 422, 429, 503)) {
            RuntimeProxyException error = assertThrows(RuntimeProxyException.class,
                    () -> operations.forward(new RuntimeResponse(status, objectMapper.createObjectNode())));

            assertEquals(status, error.getStatus().value());
            assertEquals("Agent runtime could not complete the request", error.getMessage());
        }
    }

    @Test
    void mapsUnexpectedRuntimeFailuresToBadGateway() {
        for (int status : List.of(401, 403, 500)) {
            RuntimeProxyException error = assertThrows(RuntimeProxyException.class,
                    () -> operations.forward(new RuntimeResponse(status, objectMapper.createObjectNode())));

            assertEquals(502, error.getStatus().value());
            assertEquals("Agent runtime rejected the request", error.getMessage());
        }
    }

    @Test
    void convertsJsonNodesToPlainValues() {
        assertEquals(Map.of("a", 1), operations.json(objectMapper.createObjectNode().put("a", 1)));
    }
}
