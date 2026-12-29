package com.cognora.platform.system.task;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * 过期角色信息。
 *
 * <p>数据来自 {@code db_permission.sys_user_role} 与 {@code sys_role}；用户邮箱存放在
 * {@code db_user.sys_user}，跨库不可得，因此这里不携带邮箱。</p>
 *
 * @author Deng
 * @since 2025-10-30
 */
public record ExpiredRoleInfo(
        UUID userId,
        String username,
        UUID roleId,
        String roleName,
        LocalDateTime expireTime
) {
}
