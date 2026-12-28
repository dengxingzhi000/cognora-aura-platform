package com.cognora.platform.system.sync.executor;

import com.baomidou.dynamic.datasource.annotation.DS;
import com.cognora.platform.common.log.util.LogUtils;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * 角色数据同步执行器。
 *
 * <p>作为独立 Bean 供 {@code RoleSyncHandler} 调用，使 {@code @Transactional} 与
 * {@code @DS} 能通过 Spring AOP 生效（同类自调用不会经过代理）。</p>
 *
 * <p><b>当前为占位实现</b>：尚未实际写入 {@code db_approval} 的冗余角色字段，
 * 仅记录经 {@link LogUtils#sanitizeForLog(Object)} 净化的调试日志。</p>
 *
 * @author Deng
 * @since 2025-12-16
 */
@Slf4j
@Component
public class RoleSyncExecutor {

    /**
     * 同步角色信息到 {@code db_approval}（占位实现）。
     *
     * @param roleId   角色 ID
     * @param roleName 角色名称
     * @param roleCode 角色编码
     */
    @DS("approval")
    @Transactional(rollbackFor = Exception.class)
    public void syncToApprovalDb(UUID roleId, String roleName, String roleCode) {
        if (roleId == null) {
            log.warn("[RoleSync] Skip approval sync: roleId is null");
            return;
        }
        // 更新包含该角色的审批记录 role_names 数组（占位），净化外部输入防止日志伪造。
        log.debug("[RoleSync] Would update approval records for role: {}, name: {}, code: {}",
                roleId, LogUtils.sanitizeForLog(roleName), LogUtils.sanitizeForLog(roleCode));
    }

    /**
     * 标记角色在 {@code db_approval} 中已删除（占位实现）。
     *
     * @param roleId 角色 ID
     */
    @DS("approval")
    @Transactional(rollbackFor = Exception.class)
    public void markRoleDeletedInApprovalDb(UUID roleId) {
        if (roleId == null) {
            log.warn("[RoleSync] Skip mark deleted: roleId is null");
            return;
        }
        log.debug("[RoleSync] Would mark role as deleted in approval db: {}", roleId);
    }
}
