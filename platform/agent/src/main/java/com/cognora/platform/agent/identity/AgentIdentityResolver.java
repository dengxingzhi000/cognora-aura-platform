package com.cognora.platform.agent.identity;

import com.cognora.platform.agent.dto.AgentIdentity;
import com.cognora.platform.common.constant.HttpHeaderConstants;
import com.cognora.platform.common.constant.RoleConstants;
import com.cognora.platform.common.security.util.AuthTokenContext;
import com.cognora.platform.common.tenant.TenantContextHolder;
import com.cognora.platform.common.web.util.SecurityUtils;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * Resolves the caller identity that is forwarded to the agent runtimes.
 *
 * <p>Tenant, user and role always come from the authenticated security context, never from the
 * request body. The platform token and device id are read from {@link AuthTokenContext} first and
 * fall back to the request headers for calls that enter the BFF through the gateway.
 */
public final class AgentIdentityResolver {

    private static final String ROLE_PREFIX = "ROLE_";
    private static final String BEARER_PREFIX = "Bearer ";

    private AgentIdentityResolver() {
    }

    public static AgentIdentity current() {
        String tenantId = TenantContextHolder.getRequiredTenantId().toString();
        String userId = SecurityUtils.requireCurrentUserUuid().toString();
        String authority = SecurityUtils.getAuthorities().stream()
                .filter(candidate -> candidate.startsWith(ROLE_PREFIX))
                .reduce(AgentIdentityResolver::higherPrivilegeRole)
                .orElse("");
        return new AgentIdentity(tenantId, userId, canonicalRole(authority),
                currentPlatformToken(), currentDeviceId(), null);
    }

    private static String currentDeviceId() {
        String deviceId = AuthTokenContext.getDeviceId();
        if (deviceId != null && !deviceId.isBlank()) {
            return deviceId;
        }
        if (!(RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes)) {
            return null;
        }
        String headerDeviceId = attributes.getRequest().getHeader(HttpHeaderConstants.DEVICE_ID);
        return headerDeviceId == null || headerDeviceId.isBlank() ? null : headerDeviceId.trim();
    }

    private static String currentPlatformToken() {
        String token = AuthTokenContext.getToken();
        if (token != null && !token.isBlank()) {
            return token;
        }
        if (!(RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes)) {
            return null;
        }
        String authorization = attributes.getRequest().getHeader(HttpHeaderConstants.AUTHORIZATION);
        if (authorization == null || !authorization.startsWith(BEARER_PREFIX)) {
            return null;
        }
        return authorization.substring(BEARER_PREFIX.length()).trim();
    }

    private static String canonicalRole(String authority) {
        if (RoleConstants.ROLE_SUPER_ADMIN.equals(authority) || RoleConstants.ROLE_TENANT_ADMIN.equals(authority)) {
            return "admin";
        }
        return switch (authority) {
            case "ROLE_FINANCE" -> "finance";
            case "ROLE_DEPARTMENT_MANAGER", "ROLE_MANAGER" -> "manager";
            default -> "employee";
        };
    }

    private static String higherPrivilegeRole(String left, String right) {
        return priority(left) >= priority(right) ? left : right;
    }

    private static int priority(String authority) {
        if (RoleConstants.ROLE_SUPER_ADMIN.equals(authority) || RoleConstants.ROLE_TENANT_ADMIN.equals(authority)) {
            return 5;
        }
        return switch (authority) {
            case "ROLE_FINANCE" -> 4;
            case "ROLE_DEPARTMENT_MANAGER", "ROLE_MANAGER" -> 3;
            case "ROLE_OPERATOR" -> 2;
            default -> 1;
        };
    }
}
