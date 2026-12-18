package com.cognora.platform.auth.service;

import com.cognora.platform.auth.audience.AuthAudienceResolver;
import com.cognora.platform.auth.service.Impl.SysAuthServiceImpl;
import com.cognora.platform.common.dto.user.LoginRequest;
import com.cognora.platform.common.log.service.ISysAuditLogService;
import com.cognora.platform.common.metrics.BusinessMetrics;
import com.cognora.platform.common.redis.script.LuaScriptRegistry;
import com.cognora.platform.common.rest.client.SysUserServiceClient;
import com.cognora.platform.common.security.properties.JwtProperties;
import com.cognora.platform.common.security.properties.SecurityProperties;
import com.cognora.platform.common.security.util.JwtUtils;
import com.cognora.platform.common.security.util.TotpUtils;
import com.cognora.platform.common.web.domain.SecurityUser;
import com.cognora.platform.system.api.UserDubboService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 登录失败路径：Lua 计数通过 StringRedisTemplate 执行并直接复用返回值，失败审计只记录一次。
 */
@ExtendWith(MockitoExtension.class)
class SysAuthServiceImplLoginTest {

    @Mock private AuthenticationManager authenticationManager;
    @Mock private JwtUtils jwtUtils;
    @Mock private SysUserServiceClient userServiceClient;
    @Mock private ISysAuditLogService auditLogService;
    @Mock private RedisTemplate<String, Object> redisTemplate;
    @Mock private StringRedisTemplate stringRedisTemplate;
    @Mock private SecurityProperties securityProperties;
    @Mock private JwtProperties jwtProperties;
    @Mock private BusinessMetrics businessMetrics;
    @Mock private TotpUtils totpUtils;
    @Mock private UserDubboService userDubboService;
    @Mock private TenantClaimResolver tenantClaimResolver;
    @Mock private AuthAudienceResolver authAudienceResolver;
    @Mock private LuaScriptRegistry luaScriptRegistry;

    @InjectMocks private SysAuthServiceImpl service;

    @BeforeEach
    void setUp() {
        when(luaScriptRegistry.get(anyString(), eq(Long.class)))
                .thenReturn(new DefaultRedisScript<>("return 0", Long.class));
    }

    @Test
    void failedLoginIncrementsAttemptsViaStringTemplateAndReportsRemaining() {
        when(securityProperties.getMaxLoginAttempts()).thenReturn(5);
        when(authenticationManager.authenticate(any(Authentication.class)))
                .thenThrow(new BadCredentialsException("Bad credentials"));
        // check_and_lock：未锁定（3 个参数）
        when(stringRedisTemplate.execute(any(RedisScript.class), anyList(),
                anyString(), anyString(), anyString())).thenReturn(0L);
        // increment_and_expire：返回最新计数 3（1 个参数）
        when(stringRedisTemplate.execute(any(RedisScript.class), anyList(), anyString())).thenReturn(3L);

        BadCredentialsException ex = assertThrows(BadCredentialsException.class,
                () -> service.login(loginRequest("alice"), "10.0.0.1", "device-1", null, null));

        assertTrue(ex.getMessage().contains("attempts remaining: 2"), ex.getMessage());
        verify(stringRedisTemplate, times(1)).execute(any(RedisScript.class), anyList(), anyString());
        verify(auditLogService, times(1)).recordLoginFailure(eq("alice"), eq("10.0.0.1"), anyString());
        verify(businessMetrics).recordLogin(false, "device-1");
    }

    @Test
    void mfaFailureIsAuditedOnce() {
        UUID userId = UUID.randomUUID();
        SecurityUser user = SecurityUser.builder()
                .userId(userId)
                .username("alice")
                .twoFactorEnabled(true)
                .twoFactorSecret("SECRET")
                .build();
        Authentication authentication = new UsernamePasswordAuthenticationToken(user, null, List.of());
        when(authenticationManager.authenticate(any(Authentication.class))).thenReturn(authentication);
        when(securityProperties.getMaxLoginAttempts()).thenReturn(5);
        when(stringRedisTemplate.execute(any(RedisScript.class), anyList(),
                anyString(), anyString(), anyString())).thenReturn(0L);
        when(stringRedisTemplate.execute(any(RedisScript.class), anyList(), anyString())).thenReturn(1L);

        BadCredentialsException ex = assertThrows(BadCredentialsException.class,
                () -> service.login(loginRequest("alice"), "10.0.0.1", "device-1", null, null));

        assertTrue(ex.getMessage().contains("attempts remaining: 4"), ex.getMessage());
        verify(auditLogService, times(1)).recordLoginFailure(eq("alice"), eq("10.0.0.1"), anyString());
        verify(businessMetrics).recordLoginAttempt(false, "mfa");
    }

    private static LoginRequest loginRequest(String username) {
        LoginRequest request = new LoginRequest();
        request.setUsername(username);
        request.setPassword("secret");
        return request;
    }
}
