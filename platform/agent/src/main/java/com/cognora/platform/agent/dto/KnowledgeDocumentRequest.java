package com.cognora.platform.agent.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record KnowledgeDocumentRequest(
        @NotBlank @Size(max = 128) String documentId,
        @NotBlank @Size(max = 200_000) String text,
        @Size(max = 80) String department,
        @Size(max = 32) String permission,
        @Size(max = 32) String version
) {
}
