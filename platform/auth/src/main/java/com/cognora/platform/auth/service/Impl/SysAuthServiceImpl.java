package com.cognora.platform.auth.service.Impl;

import com.cognora.platform.common.rest.client.SysUserServiceClient;
import com.cognora.platform.system.api.UserDubboService;
import com.cognora.platform.common.log.util.LogUtils;
import com.cognora.platform.common.metrics.BusinessMetrics;
import com.cognora.platform.common.web.domain.SecurityUser;
import com.cognora.platform.common.security.properties.JwtProperties;
import com.cognora.platform.common.security.properties.SecurityProperties;
import com.cognora.platform.common.security.util.JwtUtils;
import com.cognora.platform.common.log.service.ISysAuditLogService;
import com.cognora.platform.common.dto.user.LoginRequest;
import com.cognora.platform.common.dto.user.LoginResponse;
import com.cognora.platform.common.dto.user.UserInfo;
import com.cognora.platform.common.dto.user.UserSessionDTO;
import com.cognora.platform.common.exception.UnauthorizedException;
import com.cognora.platform.auth.service.ISysAuthService;
import com.cognora.platform.common.security.util.RecoveryCodeUtils;
import com.cognora.platform.common.security.util.TotpUtils;
import com.cognora.platform.common.security.util.UserAgentUtils;
import com.cognora.platform.auth.service.support.SessionLocationResolver;
import com.cognora.platform.common.redis.script.LuaScriptRegistry;
import com.cognora.platform.common.tenant.TenantContextHolder;
import com.cognora.platform.auth.service.TenantClaimResolver;
import com.cognora.platform.auth.audience.AuthAudienceResolver;
import com.cognora.platform.auth.audience.AuthAudienceResolver.ResolvedClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import jakarta.annotation.PostConstruct;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * 认证服务
 *
 * @author Deng
 * createData 2025/10/14 15:00
 * @version 1.0
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class SysAuthServiceImpl implements ISysAuthService {
    private final AuthenticationManager authenticationManager;
    private final JwtUtils jwtUtils;
    private final SysUserServiceClient userServiceClient;
    private final ISysAuditLogService auditLogService;
    private final RedisTemplate<String, Object> redisTemplate;
    private final StringRedisTemplate stringRedisTemplate;
    private final SecurityProperties securityProperties;
    private final JwtProperties jwtProperties;
    private final BusinessMetrics businessMetrics;
    private final TotpUtils totpUtils;
    private final UserDubboService userDubboService;
    private final TenantClaimResolver tenantClaimResolver;
    private final AuthAudienceResolver authAudienceResolver;

    private static final String LOGIN_ATTEMPTS_PREFIX = "login:attempts:";
    private static final String ACCOUNT_LOCK_PREFIX = "account:lock:";

    private final LuaScriptRegistry luaScriptRegistry;

    private long tokenExpirationInSeconds;

    @PostConstruct
    public void init() {
        this.tokenExpirationInSeconds = jwtProperties.getExpiration() / 1000;
    }

    @Override
    public LoginResponse login(LoginRequest request, String ipAddress, String deviceId,
                               String userAgent, String timezone) {
        String username = request.getUsername();

        // 1. Atomically check if account is locked or max attempts reached (Lua script)
        String lockKey = ACCOUNT_LOCK_PREFIX + username;
        String attemptKey = LOGIN_ATTEMPTS_PREFIX + username;
        try {
            Long locked = stringRedisTemplate.execute(
                    luaScriptRegistry.get("auth:check_and_lock", Long.class),
                    List.of(lockKey, attemptKey),
                    String.valueOf(securityProperties.getMaxLoginAttempts()),
                    String.valueOf(System.currentTimeMillis()),
                    String.valueOf(securityProperties.getLockDuration()));
            if (Long.valueOf(1L).equals(locked)) {
                auditLogService.recordLoginFailure(username, ipAddress, "Account locked or excessive login failures");
                throw new LockedException("Account locked, please try later");
            }
        } catch (LockedException e) {
            throw e;
        } catch (Exception e) {
            log.error("Redis CHECK_AND_LOCK failed for user={}: {}",
                    LogUtils.sanitizeForLog(username), LogUtils.sanitizeForLog(e.getMessage()));
            auditLogService.recordLoginFailure(username, ipAddress, "Security check unavailable: " + e.getMessage());
            throw new LockedException("Security service unavailable, please try later");
        }

        try {
            // 2. Authenticate
            Authentication authentication = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(username, request.getPassword())
            );

            SecurityUser user = (SecurityUser) authentication.getPrincipal();

            if (user == null) {
                auditLogService.recordLoginFailure(username, ipAddress, "Authentication failed: user info is empty");
                throw new BadCredentialsException("Authentication failed");
            }

            // 3. Check MFA（失败原因统一交给下方 catch 记录一次审计，避免重复写入）
            if (Boolean.TRUE.equals(user.getTwoFactorEnabled())) {
                if (!StringUtils.hasText(request.getTwoFactorCode())) {
                    businessMetrics.recordLoginAttempt(false, "mfa");
                    throw new BadCredentialsException("Two-factor authentication enabled, verification code required");
                }
                if (!verifyTwoFactor(user.getTwoFactorSecret(), request.getTwoFactorCode(), user.getUserId())) {
                    businessMetrics.recordLoginAttempt(false, "mfa");
                    throw new BadCredentialsException("Two-factor verification code incorrect");
                }
            }

            // 4. Check password expiry
            if (user.getPasswordExpireTime() != null && user.getPasswordExpireTime().isBefore(LocalDateTime.now())) {
                auditLogService.recordLogin(user.getUserId(), username, ipAddress, true, "Password expired");
                return LoginResponse.builder()
                        .accessToken(null)
                        .refreshToken(null)
                        .userId(user.getUserId())
                        .username(username)
                        .needChangePassword(true)
                        .message("Password has expired, please change your password")
                        .build();
            }

            // 5. Generate tokens
            Set<String> roles = user.getRoles() != null ? user.getRoles() : Set.of();
            Set<String> permissions = user.getPermissions() != null ? user.getPermissions() : Set.of();
            List<String> amr = Boolean.TRUE.equals(user.getTwoFactorEnabled()) ? List.of("pwd", "mfa") :
                    List.of("pwd");
            UUID tenantId = TenantContextHolder.getRequiredTenantId();
            String tenantCode = tenantClaimResolver.resolveTenantCode(tenantId);
            ResolvedClient client = authAudienceResolver.resolve(request.getClientId());
            String accessToken = jwtUtils.generateAccessToken(
                    user.getUserId(), username, roles, permissions, deviceId, ipAddress, amr,
                    tenantId, tenantCode, client.audience());
            String refreshToken = jwtUtils.generateRefreshToken(
                    user.getUserId(), username, deviceId, tenantId, tenantCode, client.audience());
            jwtUtils.recordSessionClient(user.getUserId(), deviceId, userAgent, timezone);

            // 6. Clear login attempts
            clearLoginAttempts(username);

            // 7. Update last login (Dubbo first, fallback to REST)；最后登录信息更新失败不影响已签发的令牌
            try {
                userDubboService.updateLastLogin(user.getUserId(), ipAddress, LocalDateTime.now());
            } catch (Exception ex) {
                log.warn("Dubbo updateLastLogin failed for user={}, falling back to REST: {}",
                        LogUtils.sanitizeForLog(username), LogUtils.sanitizeForLog(ex.getMessage()));
                try {
                    userServiceClient.updateLastLogin(user.getUserId(), ipAddress);
                } catch (Exception restEx) {
                    log.warn("updateLastLogin failed for user={}: {}",
                            LogUtils.sanitizeForLog(username), LogUtils.sanitizeForLog(restEx.getMessage()));
                }
            }

            // 8. Audit log
            auditLogService.recordLogin(user.getUserId(), username, ipAddress, true, "Login successful");

            // 9. Metrics
            businessMetrics.recordLogin(true, deviceId);

            log.info("User login success: {}, IP: {}, Device: {}",
                    LogUtils.sanitizeForLog(username),
                    LogUtils.sanitizeForLog(ipAddress),
                    LogUtils.sanitizeForLog(deviceId));

            return LoginResponse.builder()
                    .accessToken(accessToken)
                    .refreshToken(refreshToken)
                    .tokenType("Bearer")
                    .expiresIn(tokenExpirationInSeconds)
                    .userId(user.getUserId())
                    .username(username)
                    .realName(user.getRealName())
                    .roles(roles)
                    .permissions(permissions)
                    .needChangePassword(user.getForceChangePassword())
                    .build();

        } catch (AuthenticationException e) {
            int attempts = incrementLoginAttempts(username);
            auditLogService.recordLoginFailure(username, ipAddress, e.getMessage());

            int remainingAttempts = Math.max(0, securityProperties.getMaxLoginAttempts() - attempts);
            String message = "Invalid username or password";
            if (remainingAttempts > 0) {
                message += ", attempts remaining: " + remainingAttempts;
            }

            log.warn("Login failed for user: {}, IP: {}, Reason: {}",
                    LogUtils.sanitizeForLog(username),
                    LogUtils.sanitizeForLog(ipAddress),
                    LogUtils.sanitizeForLog(e.getMessage()));

            businessMetrics.recordLogin(false, deviceId);
            throw new BadCredentialsException(message);
        }
    }

    /**
     * 原子递增失败次数并返回最新值。
     *
     * <p>脚本通过 {@link StringRedisTemplate} 执行：Lua 的 INCR 计数器是纯字符串，
     * 而共享的 {@code RedisTemplate<String, Object>} 使用 JSON 序列化器，会把
     * {@code ARGV} 序列化成带引号的 JSON 字符串，导致 {@code PEXPIRE} 收到非法毫秒数。
     * 返回值直接复用脚本的 INCR 结果，省去一次额外的 GET。</p>
     */
    private int incrementLoginAttempts(String username) {
        String attemptKey = LOGIN_ATTEMPTS_PREFIX + username;
        try {
            Long attempts = stringRedisTemplate.execute(
                    luaScriptRegistry.get("auth:increment_and_expire", Long.class),
                    List.of(attemptKey),
                    String.valueOf(securityProperties.getLockDuration()));
            return attempts != null ? attempts.intValue() : 0;
        } catch (Exception e) {
            log.error("Redis INCR+EXPIRE failed for key={}: {}",
                    LogUtils.sanitizeForLog(attemptKey), LogUtils.sanitizeForLog(e.getMessage()));
            return 0;
        }
    }

    private void clearLoginAttempts(String username) {
        String attemptKey = LOGIN_ATTEMPTS_PREFIX + username;
        try {
            redisTemplate.delete(attemptKey);
        } catch (Exception e) {
            log.warn("Redis DELETE failed for key={}: {}",
                    LogUtils.sanitizeForLog(attemptKey), LogUtils.sanitizeForLog(e.getMessage()));
        }
    }

    private boolean verifyTwoFactor(String secret, String code, UUID userId) {
        if (!StringUtils.hasText(secret) || !StringUtils.hasText(code)) {
            return false;
        }

        boolean valid = totpUtils.verifyCode(secret, code);
        if (!valid) {
            // TOTP 不匹配时允许一次恢复码校验；恢复码由 db_user 侧原子消费，单次有效。
            return userDubboService.consumeRecoveryCode(userId, RecoveryCodeUtils.sha256Hex(code));
        }

        String replayKey = "mfa:totp:used:" + userId + ":" + code;
        try {
            Boolean firstUse = redisTemplate.opsForValue()
                    .setIfAbsent(replayKey, System.currentTimeMillis(), Duration.ofSeconds(90));
            return Boolean.TRUE.equals(firstUse);
        } catch (Exception e) {
            log.error("Redis SETNX failed for key={}: {}",
                    LogUtils.sanitizeForLog(replayKey), LogUtils.sanitizeForLog(e.getMessage()));
            return false;
        }
    }

    @Override
    public void logout(String token, UUID userId, String reason) {
        jwtUtils.revokeToken(token, reason != null ? reason : "User initiated logout");
        auditLogService.recordLogout(userId, "Logout successful");
        log.info("User logout: UserId={}", userId);
    }

    @Override
    public LoginResponse refreshToken(String refreshToken, String deviceId, String ipAddress,
                                      String userAgent, String timezone) {
        if (jwtUtils.isRefreshTokenInvalid(refreshToken)) {
            throw new BadCredentialsException("Refresh token invalid or expired");
        }

        UUID userId = jwtUtils.getUserIdFromToken(refreshToken);
        String username = jwtUtils.getUsernameFromToken(refreshToken);

        Set<String> roles = userDubboService.findRolesByUserId(userId);
        Set<String> permissions = userDubboService.findPermissionsByUserId(userId);
        roles = roles != null ? roles : Set.of();
        permissions = permissions != null ? permissions : Set.of();

        JwtUtils.TokenPair tokenPair = jwtUtils.refreshTokenWithRotation(
                refreshToken, roles, permissions, deviceId, ipAddress);
        jwtUtils.recordSessionClient(userId, deviceId, userAgent, timezone);

        log.info("Token refreshed with rotation for user: {}", username);

        return LoginResponse.builder()
                .accessToken(tokenPair.getAccessToken())
                .refreshToken(tokenPair.getRefreshToken())
                .tokenType("Bearer")
                .expiresIn(tokenExpirationInSeconds)
                .userId(userId)
                .username(username)
                .build();
    }

    @Override
    public void forceLogout(UUID userId, String reason) {
        jwtUtils.revokeAllUserTokens(userId);
        auditLogService.recordLogout(userId, "Admin force logout: " + reason);
        log.info("User force logout: UserId={}, Reason={}",
                LogUtils.sanitizeForLog(userId), LogUtils.sanitizeForLog(reason));
    }

    @Override
    public UserInfo getUserInfo(UUID userId) {
        return userDubboService.getUserInfo(userId);
    }

    @Override
    public List<UserSessionDTO> listSessions(String accessToken) {
        String token = requireToken(accessToken);
        UUID userId = jwtUtils.getUserIdFromToken(token);
        String currentDeviceId = jwtUtils.getDeviceIdFromToken(token);

        return jwtUtils.listActiveSessions(userId).stream()
                .map(session -> toSessionDTO(session, currentDeviceId))
                .toList();
    }

    @Override
    public List<UserSessionDTO> listUserSessions(UUID userId) {
        return jwtUtils.listActiveSessions(userId).stream()
                .map(session -> toSessionDTO(session, null))
                .toList();
    }

    private UserSessionDTO toSessionDTO(JwtUtils.TokenSession session, String currentDeviceId) {
        UserAgentUtils.ClientInfo client = UserAgentUtils.describe(session.getUserAgent());
        return UserSessionDTO.builder()
                .sessionId(session.getDeviceId())
                .deviceName(client.deviceName())
                .deviceType(client.deviceType())
                .ip(session.getIpAddress())
                .location(SessionLocationResolver.resolve(
                        session.getIpAddress(), session.getTimezone()))
                .userAgent(session.getUserAgent())
                .lastActiveAt(session.getIssuedAt())
                .current(currentDeviceId != null && currentDeviceId.equals(session.getDeviceId()))
                .build();
    }

    @Override
    public int revokeUserSession(UUID userId, String deviceId, String reason) {
        boolean revoked = jwtUtils.revokeDeviceToken(userId, deviceId, reason);
        if (revoked) {
            auditLogService.recordLogout(userId, "Admin revoked session: " + reason);
        }
        return revoked ? 1 : 0;
    }

    @Override
    public int logoutOtherSessions(String accessToken) {
        String token = requireToken(accessToken);
        UUID userId = jwtUtils.getUserIdFromToken(token);
        String currentDeviceId = jwtUtils.getDeviceIdFromToken(token);
        if (!StringUtils.hasText(currentDeviceId)) {
            throw new UnauthorizedException("Token is missing device binding");
        }

        int revoked = jwtUtils.revokeOtherDeviceTokens(
                userId, currentDeviceId, "User logged out other sessions");
        auditLogService.recordLogout(userId, "Other sessions revoked: " + revoked);
        log.info("Other sessions revoked: userId={} revoked={}", userId, revoked);
        return revoked;
    }

    /**
     * 会话端点只信任请求携带的访问令牌：缺少令牌时拒绝，绝不接受调用方传入的 userId。
     */
    private String requireToken(String accessToken) {
        if (!StringUtils.hasText(accessToken)) {
            throw new UnauthorizedException("Missing access token");
        }
        return accessToken;
    }
}
