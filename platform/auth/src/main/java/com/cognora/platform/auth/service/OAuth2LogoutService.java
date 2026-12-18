package com.cognora.platform.auth.service;

import com.cognora.platform.common.log.util.LogUtils;
import com.cognora.platform.common.security.util.JwtUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.oauth2.server.authorization.OAuth2Authorization;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationService;
import org.springframework.security.oauth2.server.authorization.OAuth2TokenType;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClient;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClientRepository;
import org.springframework.stereotype.Service;

import java.util.UUID;

/**
 * OAuth2 登出业务服务。
 *
 * <p>封装 token 撤销逻辑，与 Controller 解耦。</p>
 *
 * @author Deng
 * @since 2025-11-10
 * @version 1.1
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OAuth2LogoutService {
    private final OAuth2AuthorizationService authorizationService;
    private final RegisteredClientRepository registeredClientRepository;
    private final JwtUtils jwtUtils;

    /**
     * 撤销指定客户端的授权。
     *
     * <p>只有令牌实际归属的 {@link RegisteredClient} 与入参 {@code clientId} 一致时才撤销，
     * 避免拿当前令牌的 clientId 参数去删除其他客户端的授权记录。</p>
     *
     * @param accessToken access token
     * @param clientId 客户端 ID
     * @param userId 用户 ID（用于日志）
     */
    public void revokeClientAuthorization(String accessToken, String clientId, UUID userId) {
        OAuth2Authorization authorization =
                authorizationService.findByToken(accessToken, OAuth2TokenType.ACCESS_TOKEN);
        if (authorization == null) {
            log.warn("Authorization not found for userId={} clientId={}",
                    LogUtils.sanitizeForLog(userId), LogUtils.sanitizeForLog(clientId));
            return;
        }

        RegisteredClient client = registeredClientRepository.findByClientId(clientId);
        if (client == null || !client.getId().equals(authorization.getRegisteredClientId())) {
            log.warn("Authorization for userId={} does not belong to clientId={}, skip revoke",
                    LogUtils.sanitizeForLog(userId), LogUtils.sanitizeForLog(clientId));
            return;
        }

        authorizationService.remove(authorization);
        log.info("Revoked authorization for userId={} clientId={}",
                LogUtils.sanitizeForLog(userId), LogUtils.sanitizeForLog(clientId));
    }

    /**
     * 撤销用户所有 token（全局登出）。
     *
     * @param userId 用户 ID
     */
    public void revokeAllTokens(UUID userId) {
        jwtUtils.revokeAllUserTokens(userId);
        log.info("Global logout: revoked all tokens for userId={}", userId);
    }
}
