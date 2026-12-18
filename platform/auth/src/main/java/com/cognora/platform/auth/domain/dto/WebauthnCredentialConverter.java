package com.cognora.platform.auth.domain.dto;

import com.cognora.platform.auth.domain.entity.WebauthnCredential;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * WebAuthn 凭证转换器。
 * <p>
 * 实现 Entity 和 DTO 之间的转换，
 * 隐藏敏感信息（公钥等），保护数据安全。
 *
 * @author system
 * @since 2025-11-27
 */
@Component
public class WebauthnCredentialConverter {
    /**
     * 将实体转换为 DTO，移除敏感信息（公钥等）。
     *
     * @param entity 实体对象
     * @return DTO 对象
     */
    public WebauthnCredentialDTO toDTO(WebauthnCredential entity) {
        if (entity == null) {
            return null;
        }

        return WebauthnCredentialDTO.builder()
                .credentialId(entity.getCredentialId())
                .deviceName(entity.getDeviceName())
                .algorithm(entity.getAlg())
                .aaguid(entity.getAaguid())
                .transports(entity.getTransports() != null ? String.join(",", entity.getTransports()) : null)
                .authenticatorAttachment(null) // Not stored in database
                .isActive(entity.getIsActive())
                .backupState(null) // Not stored in database
                .lastUsedAt(entity.getLastUsedAt())
                .createdTime(entity.getCreateTime())
                .build();
    }

    /**
     * 批量转换。
     *
     * @param entities 实体列表
     * @return DTO 列表
     */
    public List<WebauthnCredentialDTO> toDTOList(List<WebauthnCredential> entities) {
        if (entities == null || entities.isEmpty()) {
            return List.of();
        }
        return entities.stream()
                .map(this::toDTO)
                .toList();
    }
}
