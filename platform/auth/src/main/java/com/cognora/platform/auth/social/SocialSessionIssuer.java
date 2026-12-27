package com.cognora.platform.auth.social;

import com.cognora.platform.auth.audience.AuthAudienceResolver;
import com.cognora.platform.auth.service.TenantClaimResolver;
import com.cognora.platform.common.dto.user.LoginResponse;
import com.cognora.platform.common.log.service.ISysAuditLogService;
import com.cognora.platform.common.metrics.BusinessMetrics;
import com.cognora.platform.common.security.properties.JwtProperties;
import com.cognora.platform.common.security.util.JwtUtils;
import com.cognora.platform.common.tenant.TenantContextHolder;
import com.cognora.platform.common.web.domain.SecurityUser;
import com.cognora.platform.system.api.SocialAccountDubboService.Account;
import com.cognora.platform.system.api.SocialAccountDubboService.Status;
import com.cognora.platform.system.api.UserDubboService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
class SocialSessionIssuer {
    private final JwtUtils jwtUtils;
    private final JwtProperties jwtProperties;
    private final UserDubboService users;
    private final StringRedisTemplate redis;
    private final TenantClaimResolver tenants;
    private final AuthAudienceResolver audiences;
    private final ISysAuditLogService audit;
    private final BusinessMetrics metrics;

    LoginResponse issue(Account account, SocialProvider provider, UUID tenantId, String ip, String device,
                        String userAgent, String timezone) {
        return TenantContextHolder.executeInTenantContext(tenantId,
                () -> issueInTenant(account, provider.id(), tenantId, ip, device, userAgent, timezone));
    }

    private LoginResponse issueInTenant(Account account, String provider, UUID tenantId, String ip, String device,
                                        String userAgent, String timezone) {
        if (account.getStatus() != Status.ACTIVE || Boolean.TRUE.equals(redis.hasKey("account:lock:" + account.getUsername()))) {
            throw reject(provider, ip);
        }
        SecurityUser user = users.getUserByUsername(account.getUsername());
        if (user == null || !account.getUserId().equals(user.getUserId()) || !Integer.valueOf(1).equals(user.getStatus())) {
            throw reject(provider, ip);
        }
        if (!user.isCredentialsNonExpired()) {
            return LoginResponse.builder().userId(user.getUserId()).username(user.getUsername())
                    .needChangePassword(true).message("Password has expired, please change your password").build();
        }
        Set<String> roles = user.getRoles() == null ? Set.of() : user.getRoles();
        Set<String> permissions = user.getPermissions() == null ? Set.of() : user.getPermissions();
        var audience = audiences.resolve("cognora-aura-web").audience();
        String tenantCode = tenants.resolveTenantCode(tenantId);
        String accessToken = jwtUtils.generateAccessToken(user.getUserId(), user.getUsername(), roles, permissions,
                device, ip, List.of(provider), tenantId, tenantCode, audience);
        String refreshToken = jwtUtils.generateRefreshToken(user.getUserId(), user.getUsername(), device,
                tenantId, tenantCode, audience);
        jwtUtils.recordSessionClient(user.getUserId(), device, userAgent, timezone);
        try {
            users.updateLastLogin(user.getUserId(), ip, LocalDateTime.now());
        } catch (RuntimeException ex) {
            log.warn("Could not record social login time for user {}", user.getUserId());
        }
        audit.recordLogin(user.getUserId(), user.getUsername(), ip, true, "Social login: " + provider);
        metrics.recordLogin(true, device);
        return LoginResponse.builder().accessToken(accessToken).refreshToken(refreshToken)
                .tokenType("Bearer").expiresIn(jwtProperties.getExpiration() / 1000)
                .userId(user.getUserId()).username(user.getUsername()).realName(user.getRealName())
                .roles(roles).permissions(permissions).needChangePassword(user.getForceChangePassword()).build();
    }

    private ResponseStatusException reject(String provider, String ip) {
        audit.recordLoginFailure(null, ip, "Social login failed: " + provider);
        metrics.recordLoginAttempt(false, provider);
        return new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Account is unavailable");
    }
}
