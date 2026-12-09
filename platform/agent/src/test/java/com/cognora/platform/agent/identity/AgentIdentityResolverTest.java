package com.cognora.platform.agent.identity;

import java.util.List;
import java.util.UUID;

import com.cognora.platform.agent.dto.AgentIdentity;
import com.cognora.platform.common.constant.HttpHeaderConstants;
import com.cognora.platform.common.security.util.AuthTokenContext;
import com.cognora.platform.common.tenant.TenantContextHolder;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class AgentIdentityResolverTest {

    private static final UUID TENANT_ID = UUID.fromString("019a0aee-0000-7000-8000-000000000002");
    private static final UUID USER_ID = UUID.fromString("019a0aee-0000-7000-8000-000000000003");

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
        TenantContextHolder.clear();
        AuthTokenContext.clear();
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void prefersTokenContextOverRequestHeaders() {
        authenticate("ROLE_DEPARTMENT_MANAGER");
        requestWithHeaders("Bearer header-jwt", "header-device");
        AuthTokenContext.set("context-jwt", "context-device");

        AgentIdentity identity = AgentIdentityResolver.current();

        assertEquals(TENANT_ID.toString(), identity.tenantId());
        assertEquals(USER_ID.toString(), identity.userId());
        assertEquals("manager", identity.role());
        assertEquals("context-jwt", identity.platformToken());
        assertEquals("context-device", identity.deviceId());
    }

    @Test
    void fallsBackToRequestHeadersWhenTokenContextIsEmpty() {
        authenticate("ROLE_OPERATOR");
        requestWithHeaders("Bearer header-jwt", "header-device");

        AgentIdentity identity = AgentIdentityResolver.current();

        assertEquals("header-jwt", identity.platformToken());
        assertEquals("header-device", identity.deviceId());
    }

    @Test
    void returnsNullTokenAndDeviceWithoutContextOrRequest() {
        authenticate("ROLE_OPERATOR");

        AgentIdentity identity = AgentIdentityResolver.current();

        assertNull(identity.platformToken());
        assertNull(identity.deviceId());
    }

    @Test
    void highestPrivilegeRoleWins() {
        authenticate("ROLE_OPERATOR", "ROLE_DEPARTMENT_MANAGER", "ROLE_FINANCE");

        assertEquals("finance", AgentIdentityResolver.current().role());
    }

    @Test
    void mapsRolesToRuntimeVocabulary() {
        assertEquals("admin", roleFor("ROLE_TENANT_ADMIN"));
        assertEquals("admin", roleFor("ROLE_SUPER_ADMIN"));
        assertEquals("finance", roleFor("ROLE_FINANCE"));
        assertEquals("manager", roleFor("ROLE_MANAGER"));
        assertEquals("employee", roleFor("ROLE_OPERATOR"));
        assertEquals("employee", roleFor("ROLE_SOMETHING_ELSE"));
    }

    @Test
    void defaultsToEmployeeWithoutRoleAuthorities() {
        authenticate("agent:chat:run");

        assertEquals("employee", AgentIdentityResolver.current().role());
    }

    private String roleFor(String... authorities) {
        authenticate(authorities);
        String role = AgentIdentityResolver.current().role();
        SecurityContextHolder.clearContext();
        return role;
    }

    private void authenticate(String... authorities) {
        TenantContextHolder.setTenantId(TENANT_ID);
        Jwt jwt = Jwt.withTokenValue("token").header("alg", "none").claim("userId", USER_ID.toString()).build();
        List<SimpleGrantedAuthority> granted = java.util.Arrays.stream(authorities)
                .map(SimpleGrantedAuthority::new)
                .toList();
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(jwt, null, granted));
    }

    private void requestWithHeaders(String authorization, String deviceId) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", authorization);
        request.addHeader(HttpHeaderConstants.DEVICE_ID, deviceId);
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
    }
}
