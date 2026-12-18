package com.cognora.platform.auth.service.Impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.cognora.platform.auth.domain.dto.WebauthnAuthenticationRequest;
import com.cognora.platform.auth.domain.dto.WebauthnCredentialConverter;
import com.cognora.platform.auth.domain.dto.WebauthnCredentialDTO;
import com.cognora.platform.auth.domain.dto.WebauthnRegistrationRequest;
import com.cognora.platform.auth.domain.entity.WebauthnCredential;
import com.cognora.platform.auth.mapper.WebauthnCredentialMapper;
import com.cognora.platform.auth.service.IWebauthnCredentialService;
import com.cognora.platform.auth.service.TenantClaimResolver;
import com.cognora.platform.auth.webauthn.WebAuthnConfig;
import com.cognora.platform.auth.webauthn.WebAuthnValidator;
import com.cognora.platform.common.dto.auth.TokenUpgradeResponse;
import com.cognora.platform.common.dto.auth.WebAuthnChallengeResponse;
import com.cognora.platform.common.dto.auth.WebAuthnRegisterChallengeResponse;
import com.cognora.platform.common.log.util.LogUtils;
import com.cognora.platform.common.security.properties.JwtProperties;
import com.cognora.platform.common.security.util.JwtUtils;
import com.cognora.platform.common.tenant.TenantContextHolder;
import com.cognora.platform.system.api.UserDubboService;
import com.webauthn4j.data.attestation.authenticator.COSEKey;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * WebAuthn 凭证服务实现。
 *
 * <p>挑战一次性消费（GETDEL）防重放；注册判重按 credential_id 全局唯一约束检查；
 * 角色/权限查询与令牌刷新路径一致走 Dubbo。</p>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class WebauthnCredentialServiceImpl extends ServiceImpl<WebauthnCredentialMapper, WebauthnCredential>
        implements IWebauthnCredentialService {
    private final RedisTemplate<String, Object> redisTemplate;
    private final UserDubboService userDubboService;
    private final JwtUtils jwtUtils;
    private final JwtProperties jwtProperties;
    private final WebauthnCredentialMapper credentialMapper;
    private final WebauthnCredentialConverter credentialConverter;
    private final WebAuthnValidator webAuthnValidator;
    private final WebAuthnConfig webAuthnConfig;
    private final TenantClaimResolver tenantClaimResolver;

    private static final String WA_CHALLENGE_PREFIX = "webauthn:challenge:";
    private static final String WA_REG_CHALLENGE_PREFIX = "webauthn:reg:challenge:";
    private static final String WA_CREDENTIAL_PREFIX = "webauthn:cred:";
    private static final String WA_AUTH_ATTEMPT_PREFIX = "webauthn:auth:attempt:";

    private static final int WEBAUTHN_CHALLENGE_BYTE_LENGTH = 32;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    @Override
    public WebAuthnRegisterChallengeResponse generateRegistrationChallenge(
            UUID userId, String username, String deviceId, String rpId) {
        log.info("Generating registration challenge for user={}, device={}",
                LogUtils.sanitizeForLog(userId), LogUtils.sanitizeForLog(deviceId));

        String challenge = base64Url(randomBytes());
        String key = WA_REG_CHALLENGE_PREFIX + userId + ":" + deviceId;
        long regChallengeExpiry = webAuthnConfig.getRegistrationChallengeExpirySeconds();
        try {
            redisTemplate.opsForValue().set(key, challenge, Duration.ofSeconds(regChallengeExpiry));
        } catch (Exception e) {
            log.error("Redis SET failed for key={}: {}",
                    LogUtils.sanitizeForLog(key), LogUtils.sanitizeForLog(e.getMessage()));
            throw new IllegalStateException("Failed to store registration challenge", e);
        }

        return WebAuthnRegisterChallengeResponse.builder()
                .challenge(challenge)
                .rpId(rpId)
                .timeout(regChallengeExpiry * 1000)
                .user(Map.of(
                        "id", userId,
                        "name", username,
                        "displayName", username
                ))
                .attestation("none")
                .build();
    }

    @Override
    public WebauthnCredentialDTO registerCredential(UUID userId, WebauthnRegistrationRequest request) {
        log.info("Registering WebAuthn credential for user={}, credentialId={}",
                LogUtils.sanitizeForLog(userId), LogUtils.sanitizeForLog(request.getCredentialId()));

        // credential_id 全局唯一（含已停用记录），按凭证 ID 全局判重，避免撞唯一约束变成 500
        if (credentialMapper.findByCredentialId(request.getCredentialId()) != null) {
            throw new IllegalStateException("Credential ID already exists");
        }

        String challengeKey = WA_REG_CHALLENGE_PREFIX + userId + ":" + request.getDeviceId();
        String expectedChallenge = consumeChallenge(challengeKey, "registration");
        if (expectedChallenge == null) {
            throw new IllegalStateException("Registration challenge expired or does not exist");
        }

        WebAuthnValidator.RegistrationResult validationResult = webAuthnValidator.validateRegistration(
                request.getClientDataJSON(),
                request.getAttestationObject(),
                expectedChallenge
        );

        WebauthnCredential credential = WebauthnCredential.builder()
                .id(UUID.randomUUID())
                .credentialId(validationResult.getCredentialIdBase64())
                .userId(userId)
                .publicKeyPem(Base64.getEncoder().encodeToString(
                        webAuthnValidator.serializeCOSEKey(validationResult.publicKey())))
                .alg(getAlgorithmName(validationResult.publicKey()))
                .signCount(validationResult.signCount())
                .deviceName(request.getDeviceName())
                .aaguid(validationResult.getAaguid())
                .transports(splitTransports(request.getTransports()))
                .isActive(true)
                .build();

        try {
            credentialMapper.insert(credential);
        } catch (DuplicateKeyException e) {
            // 并发注册同一凭证时由数据库唯一约束兜底
            throw new IllegalStateException("Credential ID already exists", e);
        }

        log.info("Successfully registered WebAuthn credential for user={}, credentialId={}",
                LogUtils.sanitizeForLog(userId), LogUtils.sanitizeForLog(credential.getCredentialId()));
        return credentialConverter.toDTO(credential);
    }

    /**
     * COSE 算法编号 → 算法名称。编号见 IANA COSE Algorithms 注册表。
     */
    private static String getAlgorithmName(COSEKey coseKey) {
        if (coseKey == null || coseKey.getAlgorithm() == null) {
            return "ES256";
        }
        return switch ((int) coseKey.getAlgorithm().getValue()) {
            case -7 -> "ES256";
            case -35 -> "ES384";
            case -36 -> "ES512";
            case -37 -> "PS256";
            case -38 -> "PS384";
            case -39 -> "PS512";
            case -257 -> "RS256";
            case -258 -> "RS384";
            case -259 -> "RS512";
            case -8 -> "EdDSA";
            default -> "UNKNOWN";
        };
    }

    @Override
    public WebAuthnChallengeResponse generateAuthenticationChallenge(
            UUID userId, String deviceId, String rpId) {
        log.info("Generating authentication challenge for user={}, device={}",
                LogUtils.sanitizeForLog(userId), LogUtils.sanitizeForLog(deviceId));

        String challenge = base64Url(randomBytes());
        String key = WA_CHALLENGE_PREFIX + userId + ":" + deviceId;
        long challengeExpiry = webAuthnConfig.getChallengeExpirySeconds();
        try {
            redisTemplate.opsForValue().set(key, challenge, Duration.ofSeconds(challengeExpiry));
        } catch (Exception e) {
            log.error("Redis SET failed for key={}: {}",
                    LogUtils.sanitizeForLog(key), LogUtils.sanitizeForLog(e.getMessage()));
            throw new IllegalStateException("Failed to store authentication challenge", e);
        }

        List<WebauthnCredential> creds = credentialMapper.listActiveCredentials(userId);
        List<Map<String, Object>> allowCredentials = creds.stream()
                .map(c -> {
                    Map<String, Object> cred = new HashMap<>();
                    cred.put("id", c.getCredentialId());
                    cred.put("type", "public-key");
                    if (c.getTransports() != null) {
                        cred.put("transports", Arrays.asList(c.getTransports()));
                    }
                    return cred;
                })
                .toList();

        return WebAuthnChallengeResponse.builder()
                .challenge(challenge)
                .rpId(rpId)
                .timeout(challengeExpiry * 1000)
                .allowCredentials(allowCredentials)
                .userVerification("preferred")
                .build();
    }

    @Override
    public TokenUpgradeResponse authenticateAndUpgradeToken(
            UUID userId, String username, WebauthnAuthenticationRequest request,
            String deviceId, String ipAddress, String userAgent, String timezone) {
        log.info("Authenticating WebAuthn for user={}, credentialId={}",
                LogUtils.sanitizeForLog(userId), LogUtils.sanitizeForLog(request.getCredentialId()));

        String key = WA_CHALLENGE_PREFIX + userId + ":" + deviceId;
        String expectedChallenge = consumeChallenge(key, "authentication");
        if (expectedChallenge == null) {
            throw new IllegalStateException("WebAuthn challenge expired or does not exist");
        }

        WebauthnCredential credential = credentialMapper.findByUserIdAndCredId(userId, request.getCredentialId());
        if (credential == null || !credential.isAvailable()) {
            throw new IllegalStateException("Credential does not exist or is disabled");
        }

        if (!credential.isCounterValid(request.getSignCount())) {
            log.warn("Invalid signature counter for user={}, credentialId={}, expected>{}, got={}",
                    LogUtils.sanitizeForLog(userId),
                    LogUtils.sanitizeForLog(request.getCredentialId()),
                    LogUtils.sanitizeForLog(credential.getSignCount()),
                    LogUtils.sanitizeForLog(request.getSignCount()));
            throw new IllegalStateException("Signature counter invalid, possible clone attack");
        }

        byte[] storedPublicKey = Base64.getDecoder().decode(credential.getPublicKeyPem());
        WebAuthnValidator.AuthenticationResult authResult = webAuthnValidator.validateAuthentication(
                request.getCredentialId(),
                request.getClientDataJSON(),
                request.getAuthenticatorData(),
                request.getSignature(),
                expectedChallenge,
                storedPublicKey,
                credential.getSignCount()
        );

        credentialMapper.updateSignCount(userId, request.getCredentialId(), authResult.newSignCount());

        Set<String> roles = userDubboService.findRolesByUserId(userId);
        Set<String> permissions = userDubboService.findPermissionsByUserId(userId);
        roles = roles != null ? roles : Set.of();
        permissions = permissions != null ? permissions : Set.of();

        List<String> amr = List.of("pwd", "webauthn");
        UUID tenantId = TenantContextHolder.getRequiredTenantId();
        String tenantCode = tenantClaimResolver.resolveTenantCode(tenantId);
        String accessToken = jwtUtils.generateAccessToken(
                userId, username, roles, permissions, deviceId, ipAddress, amr, tenantId, tenantCode);
        jwtUtils.recordSessionClient(userId, deviceId, userAgent, timezone);

        log.info("Successfully authenticated user={} with WebAuthn", LogUtils.sanitizeForLog(userId));

        return TokenUpgradeResponse.builder()
                .accessToken(accessToken)
                .tokenType("Bearer")
                .expiresIn(jwtProperties.getExpiration() / 1000)
                .build();
    }

    @Override
    public List<WebauthnCredentialDTO> listActiveCredentials(UUID userId) {
        log.debug("Listing active credentials for user={}", userId);
        List<WebauthnCredential> credentials = credentialMapper.listActiveCredentials(userId);
        return credentialConverter.toDTOList(credentials);
    }

    @Override
    public WebauthnCredentialDTO updateDeviceName(UUID userId, String credentialId, String deviceName) {
        log.info("Updating device name for user={}, credentialId={}",
                LogUtils.sanitizeForLog(userId), LogUtils.sanitizeForLog(credentialId));

        int updated = credentialMapper.updateDeviceName(userId, credentialId, deviceName);
        if (updated == 0) {
            throw new IllegalStateException("Credential not found or update failed");
        }

        WebauthnCredential credential = credentialMapper.findByUserIdAndCredId(userId, credentialId);
        return credentialConverter.toDTO(credential);
    }

    @Override
    public void deactivateCredential(UUID userId, String credentialId) {
        log.info("Deactivating credential for user={}, credentialId={}",
                LogUtils.sanitizeForLog(userId), LogUtils.sanitizeForLog(credentialId));

        int updated = credentialMapper.disableCredential(userId, credentialId);
        if (updated == 0) {
            throw new IllegalStateException("Credential not found or deactivation failed");
        }

        evictCredentialCache(userId, credentialId);
    }

    @Override
    public void deleteCredential(UUID userId, String credentialId) {
        log.info("Deleting credential for user={}, credentialId={}",
                LogUtils.sanitizeForLog(userId), LogUtils.sanitizeForLog(credentialId));

        int deleted = credentialMapper.deleteByUserIdAndCredId(userId, credentialId);
        if (deleted == 0) {
            throw new IllegalStateException("Credential not found or deletion failed");
        }

        evictCredentialCache(userId, credentialId);
    }

    @Override
    public List<WebauthnCredentialDTO> checkCredentialHealth(UUID userId) {
        log.debug("Checking credential health for user={}", userId);

        long inactiveDays = webAuthnConfig.getCredentialInactiveDays();
        LocalDateTime inactiveThreshold = LocalDateTime.now().minusDays(inactiveDays);

        List<WebauthnCredential> unhealthy = new ArrayList<>();
        for (WebauthnCredential credential : credentialMapper.listActiveCredentials(userId)) {
            if (credential.getLastUsedAt() != null && credential.getLastUsedAt().isBefore(inactiveThreshold)) {
                log.warn("Credential {} for user {} has been inactive for over {} days",
                        LogUtils.sanitizeForLog(credential.getCredentialId()),
                        LogUtils.sanitizeForLog(userId), inactiveDays);
                unhealthy.add(credential);
            }
        }

        return credentialConverter.toDTOList(unhealthy);
    }

    @Override
    public void logAuthenticationAttempt(UUID userId, String credentialId,
                                          boolean success, String ipAddress, String userAgent) {
        String key = WA_AUTH_ATTEMPT_PREFIX + userId + ":" + credentialId + ":" + System.currentTimeMillis();
        Map<String, Object> attempt = new HashMap<>();
        attempt.put("success", success);
        attempt.put("ipAddress", ipAddress);
        attempt.put("userAgent", userAgent);
        attempt.put("timestamp", LocalDateTime.now().toString());

        try {
            redisTemplate.opsForHash().putAll(key, attempt);
            redisTemplate.expire(key, Duration.ofDays(webAuthnConfig.getAuthAttemptRetentionDays()));
        } catch (Exception e) {
            log.error("Redis HSET+EXPIRE failed for key={}: {}",
                    LogUtils.sanitizeForLog(key), LogUtils.sanitizeForLog(e.getMessage()));
        }

        if (!success) {
            log.warn("Failed WebAuthn authentication attempt for user={}, credentialId={}, ip={}",
                    LogUtils.sanitizeForLog(userId),
                    LogUtils.sanitizeForLog(credentialId),
                    LogUtils.sanitizeForLog(ipAddress));
        }
    }

    /**
     * 读取并立即删除挑战（GETDEL），保证一次挑战只能用于一次校验，防止重放与并发复用。
     *
     * @return 挑战值；不存在或已过期时返回 {@code null}
     */
    private String consumeChallenge(String key, String scenario) {
        try {
            Object value = redisTemplate.opsForValue().getAndDelete(key);
            return value != null ? value.toString() : null;
        } catch (Exception e) {
            log.error("Redis GETDEL failed for {} challenge key={}: {}",
                    scenario, LogUtils.sanitizeForLog(key), LogUtils.sanitizeForLog(e.getMessage()));
            throw new IllegalStateException("Failed to retrieve " + scenario + " challenge", e);
        }
    }

    private void evictCredentialCache(UUID userId, String credentialId) {
        String cacheKey = WA_CREDENTIAL_PREFIX + userId + ":" + credentialId;
        try {
            redisTemplate.delete(cacheKey);
        } catch (Exception e) {
            log.warn("Redis DELETE failed for key={}: {}",
                    LogUtils.sanitizeForLog(cacheKey), LogUtils.sanitizeForLog(e.getMessage()));
        }
    }

    private static String[] splitTransports(String transports) {
        if (transports == null || transports.isBlank()) {
            return null;
        }
        String[] cleaned = Arrays.stream(transports.split(","))
                .map(String::trim)
                .filter(value -> !value.isEmpty())
                .toArray(String[]::new);
        return cleaned.length > 0 ? cleaned : null;
    }

    private static byte[] randomBytes() {
        byte[] bytes = new byte[WEBAUTHN_CHALLENGE_BYTE_LENGTH];
        SECURE_RANDOM.nextBytes(bytes);
        return bytes;
    }

    private static String base64Url(byte[] bytes) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
