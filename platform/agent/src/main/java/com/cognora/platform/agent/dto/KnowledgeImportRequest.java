package com.cognora.platform.agent.dto;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 知识导入：来源三选一——{@code stagedId}（单个暂存）、{@code documents}（批量暂存）
 * 或 {@code text}（贴文本）。这里的约束只挡明显错误的请求，来源互斥由运行时校验。
 */
public record KnowledgeImportRequest(
        @Pattern(regexp = "^[A-Za-z0-9]{8,64}$") String stagedId,
        @Size(min = 1, max = 20) List<@Valid DocumentRef> documents,
        @Size(max = 400_000) String text,
        @Pattern(regexp = "^[A-Za-z0-9][A-Za-z0-9._-]{0,127}$") String documentId,
        @Size(max = 128) String version,
        @Size(max = 64) String department,
        @Size(max = 32) String permission
) {

    /** 批量导入里的单个来源；{@code documentId} 省略时由运行时按文件名派生。 */
    public record DocumentRef(
            @NotBlank @Pattern(regexp = "^[A-Za-z0-9]{8,64}$") String stagedId,
            @Pattern(regexp = "^[A-Za-z0-9][A-Za-z0-9._-]{0,127}$") String documentId
    ) {
    }
}
