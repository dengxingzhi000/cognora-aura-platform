package com.cognora.platform.system.service.dubbo;

import com.baomidou.dynamic.datasource.annotation.DS;
import com.cognora.platform.common.util.UUIDv7Util;
import com.cognora.platform.system.api.SocialAccountDubboService;
import com.cognora.platform.system.domain.entity.SysUser;
import com.cognora.platform.system.mapper.SocialAccountMapper;
import com.cognora.platform.system.mapper.SysUserOauthMapper;
import lombok.RequiredArgsConstructor;
import org.apache.dubbo.config.annotation.DubboService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@DubboService
@Component
@DS("user")
@RequiredArgsConstructor
public class SocialAccountDubboServiceImpl implements SocialAccountDubboService {
    private final SocialAccountMapper accounts;
    private final SysUserOauthMapper bindings;
    private final PasswordEncoder passwords;

    @Override
    @Transactional
    public Account bind(UUID tenantId, String provider, String subject, String verifiedEmail,
                        String name, String picture, boolean autoProvision) {
        String email = verifiedEmail == null ? null : verifiedEmail.strip().toLowerCase(Locale.ROOT);
        if (email != null && (email.length() > 128 || email.indexOf('@') < 1)) {
            email = null;
        }
        name = limit(name, 64);
        picture = limit(picture, 512);

        SysUser bound = accounts.findBoundUser(tenantId, provider, subject);
        if (bound != null) {
            if (isActive(bound)) {
                accounts.updateProfile(bound.getId(), provider, subject, email, name, picture);
            }
            return result(bound);
        }
        if (email == null) {
            return failure(Status.EMAIL_REQUIRED);
        }

        // Serialize first logins for an email, then lock any existing user before checking bindings.
        accounts.serializeByEmail(email);
        bound = accounts.findBoundUser(tenantId, provider, subject);
        if (bound != null) {
            return result(bound);
        }
        List<SysUser> matches = accounts.lockByEmail(tenantId, email);
        if (matches.size() > 1) {
            return failure(Status.AMBIGUOUS);
        }
        if (matches.isEmpty() && !autoProvision) {
            return failure(Status.NOT_REGISTERED);
        }

        boolean provisioned = matches.isEmpty();
        SysUser user = provisioned ? provision(tenantId, email, name, picture) : matches.getFirst();
        if (!isActive(user)) {
            return failure(Status.INACTIVE);
        }
        if (bindings.existsByUserIdAndProvider(user.getId(), provider)) {
            return failure(Status.ALREADY_BOUND);
        }
        if (accounts.bind(user.getId(), provider, subject, email, name, picture) == 0) {
            // A concurrently assigned or soft-deleted provider identity must never move to another user.
            if (provisioned) {
                throw new IllegalStateException("Social identity changed during account provisioning");
            }
            return findActive(tenantId, provider, subject, user.getId());
        }
        return result(user);
    }

    @Override
    public Account findActive(UUID tenantId, String provider, String subject, UUID expectedUserId) {
        SysUser user = accounts.findBoundUser(tenantId, provider, subject);
        return user != null && expectedUserId.equals(user.getId()) ? result(user) : failure(Status.INACTIVE);
    }

    private SysUser provision(UUID tenantId, String email, String name, String picture) {
        UUID id = UUIDv7Util.generate();
        String prefix = email.substring(0, email.indexOf('@')).replaceAll("[^a-z0-9_-]", "_");
        prefix = limit(prefix, 35);
        String password = passwords.encode(UUID.randomUUID().toString());
        boolean scoped = accounts.hasTenantColumn();
        String username = prefix;
        if (insertUser(scoped, tenantId, id, username, password, email, name, picture) == 0) {
            username = prefix + "_" + id.toString().replace("-", "").substring(12);
            if (insertUser(scoped, tenantId, id, username, password, email, name, picture) == 0) {
                throw new IllegalStateException("Unable to allocate a social account username");
            }
        }
        SysUser user = new SysUser();
        user.setId(id);
        user.setUsername(username);
        user.setStatus(1);
        return user;
    }

    private int insertUser(boolean scoped, UUID tenantId, UUID id, String username, String password,
                           String email, String name, String picture) {
        return scoped ? accounts.provisionForTenant(id, username, password, email, name, picture, tenantId)
                : accounts.provision(id, username, password, email, name, picture);
    }

    private static boolean isActive(SysUser user) {
        return Integer.valueOf(1).equals(user.getStatus())
                && (user.getLockedUntil() == null || !user.getLockedUntil().isAfter(LocalDateTime.now()));
    }

    private static Account result(SysUser user) {
        return isActive(user) ? new Account(Status.ACTIVE, user.getId(), user.getUsername()) : failure(Status.INACTIVE);
    }

    private static Account failure(Status status) {
        return new Account(status, null, null);
    }

    private static String limit(String value, int length) {
        if (value == null || value.codePointCount(0, value.length()) <= length) {
            return value;
        }
        return value.substring(0, value.offsetByCodePoints(0, length));
    }
}
