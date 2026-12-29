package com.cognora.platform.auth.social;

import com.cognora.platform.auth.audience.AuthAudienceResolver;
import com.cognora.platform.auth.service.TenantClaimResolver;
import com.cognora.platform.common.log.service.ISysAuditLogService;
import com.cognora.platform.common.metrics.BusinessMetrics;
import com.cognora.platform.common.security.properties.JwtProperties;
import com.cognora.platform.common.security.util.JwtUtils;
import com.cognora.platform.common.tenant.TenantContextHolder;
import com.cognora.platform.common.web.domain.SecurityUser;
import com.cognora.platform.system.api.SocialAccountDubboService;
import com.cognora.platform.system.api.UserDubboService;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SocialLoginServiceTest {
    @ParameterizedTest
    @EnumSource(SocialProvider.class)
    void ticketCreatesOnePlatformSessionWithTheRealAuthenticationMethod(SocialProvider provider) {
        UUID tenant = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        String browser = "b".repeat(43);
        String ticket = "t".repeat(43);
        var client = new SocialAuthProperties.Client("client", "secret", URI.create("https://console.example/callback"));
        var properties = new SocialAuthProperties(true, tenant, URI.create("https://console.example"), false, client, client);
        var store = mock(SocialAuthStore.class);
        var accounts = mock(SocialAccountDubboService.class);
        var users = mock(UserDubboService.class);
        var jwt = mock(JwtUtils.class);
        var tenants = mock(TenantClaimResolver.class);
        var audiences = mock(AuthAudienceResolver.class);
        var audit = mock(ISysAuditLogService.class);
        var metrics = mock(BusinessMetrics.class);
        var sessions = new SocialSessionIssuer(jwt, new JwtProperties(), users, mock(StringRedisTemplate.class),
                tenants, audiences, audit, metrics);
        var service = new SocialLoginService(properties, store, JsonMapper.builder().build(), sessions, audit, metrics);
        ReflectionTestUtils.setField(service, "socialAccounts", accounts);

        when(store.consumeTicket(browser, ticket))
                .thenReturn(new SocialAuthStore.Ticket(provider, "sub", userId, tenant))
                .thenReturn(null);
        when(accounts.findActive(tenant, provider.id(), "sub", userId)).thenReturn(
                new SocialAccountDubboService.Account(SocialAccountDubboService.Status.ACTIVE, userId, "alice"));
        when(users.getUserByUsername("alice")).thenReturn(SecurityUser.builder().userId(userId)
                .username("alice").realName("Alice").status(1).twoFactorEnabled(true)
                .roles(Set.of("role")).permissions(Set.of("permission")).build());
        when(tenants.resolveTenantCode(tenant)).thenReturn("tenant");
        when(audiences.resolve("cognora-aura-web")).thenReturn(
                new AuthAudienceResolver.ResolvedClient("cognora-aura-web", "cognora-admin"));
        when(jwt.generateAccessToken(userId, "alice", Set.of("role"), Set.of("permission"), "browser-device",
                "127.0.0.1", List.of(provider.id()), tenant, "tenant", "cognora-admin")).thenReturn("platform-access");
        when(jwt.generateRefreshToken(userId, "alice", "browser-device", tenant, "tenant", "cognora-admin"))
                .thenReturn("platform-refresh");

        var response = service.exchange(browser, ticket, "127.0.0.1", "browser-device", "agent", "UTC");

        assertThat(response.getAccessToken()).isEqualTo("platform-access");
        assertThat(response.getRefreshToken()).isEqualTo("platform-refresh");
        assertThat(response.getTokenType()).isEqualTo("Bearer");
        assertThat(response.getPermissions()).containsExactly("permission");
        assertThat(TenantContextHolder.getTenantId()).isNull();
        verify(jwt).recordSessionClient(userId, "browser-device", "agent", "UTC");
        verify(audit).recordLogin(userId, "alice", "127.0.0.1", true, "Social login: " + provider.id());
        assertThatThrownBy(() -> service.exchange(browser, ticket, "127.0.0.1", "browser-device", "agent", "UTC"))
                .isInstanceOf(ResponseStatusException.class);
        verify(accounts, times(1)).findActive(tenant, provider.id(), "sub", userId);
    }
}
