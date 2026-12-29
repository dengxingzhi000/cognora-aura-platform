package com.cognora.platform.system.service.support;

import com.cognora.platform.common.web.domain.SecurityUser;
import com.cognora.platform.system.service.permission.SysPermissionService;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.PermissionEvaluator;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

import java.io.Serializable;

/**
 * 自定义权限评估器。
 *
 * <p>实现 Spring Security 的 {@link PermissionEvaluator}，把 {@code hasPermission(...)} 表达式
 * 接到本服务的权限查询上；属于外部契约的适配器，因此放在 {@code service.support}。</p>
 *
 * @author Deng
 * createData 2025/10/14 14:59
 * @version 1.0
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class CustomPermissionEvaluator implements PermissionEvaluator {
    private final SysPermissionService permissionService;

    /**
     * 判断用户是否拥有指定权限。
     */
    @Override
    public boolean hasPermission(@NonNull Authentication authentication, Object targetDomainObject,
                                 @NonNull Object permission) {
        if (!(authentication.getPrincipal() instanceof SecurityUser user)) {
            return false;
        }

        String permissionCode = permission.toString();

        // 检查用户是否拥有该权限
        boolean hasPermission = permissionService.hasPermission(user.getUserId(), permissionCode);

        log.debug("Permission check - User: {}, Permission: {}, Result: {}",
                user.getUsername(), permissionCode, hasPermission);

        return hasPermission;
    }

    /**
     * 判断用户是否拥有指定资源的权限（基于资源 ID）。
     */
    @Override
    public boolean hasPermission(@NonNull Authentication authentication, @NonNull Serializable targetId,
                                 @NonNull String targetType, @NonNull Object permission) {
        if (!(authentication.getPrincipal() instanceof SecurityUser user)) {
            return false;
        }

        // 可以实现更复杂的资源级权限控制
        // 例如：检查用户是否可以访问特定 ID 的资源
        boolean hasPermission = permissionService.hasResourcePermission(
                user.getUserId(), targetType, targetId, permission.toString());

        log.debug("Resource permission check - User: {}, TargetType: {}, TargetId: {}, Permission: {}, Result: {}",
                user.getUsername(), targetType, targetId, permission, hasPermission);

        return hasPermission;
    }
}
