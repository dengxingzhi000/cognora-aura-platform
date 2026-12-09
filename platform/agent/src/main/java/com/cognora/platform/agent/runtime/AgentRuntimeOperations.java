package com.cognora.platform.agent.runtime;

import com.cognora.platform.agent.client.AgentRuntimeClient.RuntimeResponse;
import com.cognora.platform.agent.exception.RuntimeProxyException;
import com.cognora.platform.common.response.ApiResponse;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;

/**
 * Turns an agent-runtime response into the BFF's HTTP contract.
 *
 * <p>Successful responses keep the runtime status code. Runtime authentication failures are
 * deliberately reported as {@code 502}: the caller is authorized at the BFF, the runtime is the
 * unhealthy hop. Contract errors (validation, conflicts, rate limits, unavailable) are preserved
 * so the SPA can react to them.
 */
@Component
@RequiredArgsConstructor
public class AgentRuntimeOperations {

    private final ObjectMapper objectMapper;

    public ResponseEntity<ApiResponse<Object>> forward(RuntimeResponse response) {
        if (response.isSuccess()) {
            return ResponseEntity.status(response.status()).body(ApiResponse.success(json(response.body())));
        }
        HttpStatus status = switch (response.status()) {
            case 400, 404, 409, 413, 422, 429, 503 -> HttpStatus.valueOf(response.status());
            default -> HttpStatus.BAD_GATEWAY;
        };
        String message = status == HttpStatus.BAD_GATEWAY
                ? "Agent runtime rejected the request"
                : "Agent runtime could not complete the request";
        throw new RuntimeProxyException(status, message);
    }

    public Object json(JsonNode node) {
        return objectMapper.convertValue(node, Object.class);
    }
}
