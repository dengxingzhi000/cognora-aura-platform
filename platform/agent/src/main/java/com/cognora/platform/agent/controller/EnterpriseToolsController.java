package com.cognora.platform.agent.controller;

import com.cognora.platform.agent.client.AgentRuntimeClient;
import com.cognora.platform.agent.identity.AgentIdentityResolver;
import com.cognora.platform.agent.runtime.AgentRuntimeOperations;
import com.cognora.platform.common.response.ApiResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/agent")
@RequiredArgsConstructor
public class EnterpriseToolsController {

    private final AgentRuntimeClient client;
    private final AgentRuntimeOperations operations;

    @GetMapping("/workflows")
    @PreAuthorize("hasAuthority('agent:workflows:view')")
    public ResponseEntity<ApiResponse<Object>> workflows() {
        return operations.forward(
                client.enterprise("GET", "/workflows", null, null, AgentIdentityResolver.current()));
    }
}
