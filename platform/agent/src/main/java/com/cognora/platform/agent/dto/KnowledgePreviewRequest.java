package com.cognora.platform.agent.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 分片预览请求：只回答「会切成几段、前几段长什么样」，不写库。
 */
public record KnowledgePreviewRequest(
        @NotBlank @Size(max = 400_000) String text,
        @Min(1) @Max(10) Integer limit
) {
}
