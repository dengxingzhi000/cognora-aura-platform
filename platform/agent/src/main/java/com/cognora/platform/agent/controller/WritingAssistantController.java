package com.cognora.platform.agent.controller;

import com.cognora.platform.agent.client.AgentRuntimeClient;
import com.cognora.platform.agent.client.AgentRuntimeClient.RuntimeResponse;
import com.cognora.platform.agent.dto.AgentIdentity;
import com.cognora.platform.agent.dto.WritingAssistanceRequest;
import com.cognora.platform.agent.identity.AgentIdentityResolver;
import com.cognora.platform.agent.runtime.AgentPayloads;
import com.cognora.platform.common.log.annotation.AuditLog;
import com.cognora.platform.common.response.ApiResponse;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/agent")
@RequiredArgsConstructor
public class WritingAssistantController {

    private final AgentRuntimeClient client;
    private final ObjectMapper objectMapper;
    private final AgentPayloads payloads;

    @PostMapping("/writing-assistant")
    @PreAuthorize("hasAuthority('agent:writing:use')")
    @AuditLog(operation = "AI 辅助生成业务描述", businessType = "AGENT_WRITING", riskLevel = 1,
            recordParams = false, recordResult = false)
    public ResponseEntity<ApiResponse<Object>> generate(@Valid @RequestBody WritingAssistanceRequest request) {
        AgentIdentity identity = AgentIdentityResolver.current();
        RuntimeResponse response = client.enterprise("POST", "/writing-assistant", null,
                payloads.writing(request), identity);
        if (response.isSuccess()) {
            String text = response.body().path("text").asText("");
            if (text.isBlank() || text.length() > request.maxLength()) {
                return failure(HttpStatus.BAD_GATEWAY, "AI 写作助手生成失败，请重试");
            }
            return ResponseEntity.status(response.status()).body(ApiResponse.success(
                    objectMapper.convertValue(response.body(), Object.class)));
        }
        return failure(mapStatus(response.status()), messageFor(response));
    }

    private HttpStatus mapStatus(int runtimeStatus) {
        return switch (runtimeStatus) {
            case 422, 429, 503 -> HttpStatus.valueOf(runtimeStatus);
            default -> HttpStatus.BAD_GATEWAY;
        };
    }

    private String messageFor(RuntimeResponse response) {
        if (response.status() == 422) {
            String code = response.body().path("detail").path("code").asText("");
            return "SENSITIVE_CONTENT_REJECTED".equals(code)
                    ? "请勿提交密码、密钥等敏感信息"
                    : "请求内容不符合 AI 写作助手要求";
        }
        return switch (response.status()) {
            case 429 -> "AI 生成过于频繁，请稍后再试";
            case 503 -> "AI 写作助手尚未配置或暂不可用";
            default -> "AI 写作助手生成失败，请重试";
        };
    }

    private ResponseEntity<ApiResponse<Object>> failure(HttpStatus status, String message) {
        return ResponseEntity.status(status).body(ApiResponse.fail(status.value(), message));
    }
}
