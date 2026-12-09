package com.cognora.platform.agent.dto;

import java.util.Map;

import jakarta.validation.constraints.NotNull;

public record WorkflowRunRequest(@NotNull Map<String, Object> input) {
}
