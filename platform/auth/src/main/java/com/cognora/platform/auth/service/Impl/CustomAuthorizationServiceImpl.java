package com.cognora.platform.auth.service.Impl;

import com.cognora.platform.auth.service.ICustomAuthorizationService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.server.authorization.OAuth2Authorization;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationCode;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationService;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClient;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Set;

/**
 * 实现自定义授权服务。
 *
 * @author Deng
 * createData 2025/11/10 10:30
 * @version 1.0
 */
@Service
@RequiredArgsConstructor
public class CustomAuthorizationServiceImpl implements ICustomAuthorizationService {
    private static final Duration AUTHORIZATION_CODE_TTL = Duration.ofMinutes(5);
    private static final int AUTHORIZATION_CODE_BYTES = 32;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final Base64.Encoder BASE64_URL_ENCODER = Base64.getUrlEncoder().withoutPadding();

    private final OAuth2AuthorizationService authorizationService;

    @Override
    public OAuth2Authorization createAuthorization(RegisteredClient client, Authentication principal,
                                                   Set<String> authorizedScopes) {

        OAuth2Authorization.Builder builder = OAuth2Authorization.withRegisteredClient(client)
                .principalName(principal.getName())
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .authorizedScopes(authorizedScopes);

        // 生成授权码：共享 SecureRandom 并直接取随机字节，避免每次调用 getInstanceStrong() 的阻塞与开销
        Instant issuedAt = Instant.now();
        OAuth2AuthorizationCode authorizationCode = new OAuth2AuthorizationCode(
                generateAuthorizationCode(),
                issuedAt,
                issuedAt.plus(AUTHORIZATION_CODE_TTL)
        );

        builder.token(authorizationCode);

        OAuth2Authorization authorization = builder.build();
        authorizationService.save(authorization);

        return authorization;
    }

    private static String generateAuthorizationCode() {
        byte[] bytes = new byte[AUTHORIZATION_CODE_BYTES];
        SECURE_RANDOM.nextBytes(bytes);
        return BASE64_URL_ENCODER.encodeToString(bytes);
    }
}
