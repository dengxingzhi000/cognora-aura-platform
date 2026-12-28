package com.cognora.platform.system.sync.executor;

import com.baomidou.dynamic.datasource.annotation.DS;
import com.cognora.platform.common.log.util.LogUtils;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * 部门数据同步执行器。
 *
 * <p>作为独立 Bean 供 {@code DeptSyncHandler} 调用，使 {@code @Transactional} 与
 * {@code @DS} 能通过 Spring AOP 生效（同类自调用不会经过代理）。</p>
 *
 * <p><b>当前为占位实现</b>：尚未实际写入 {@code db_audit} / {@code db_approval} 的冗余部门名称字段，
 * 仅记录调试日志。审计日志通常不修改历史记录，正式实现前需确认目标表字段与更新策略。</p>
 *
 * @author Deng
 * @since 2025-12-16
 */
@Slf4j
@Component
public class DeptSyncExecutor {

    /**
     * 同步部门信息到 {@code db_audit}（占位实现）。
     *
     * @param deptId   部门 ID
     * @param deptName 部门名称
     */
    @DS("audit")
    @Transactional(rollbackFor = Exception.class)
    public void syncToAuditDb(UUID deptId, String deptName) {
        if (deptId == null) {
            log.warn("[DeptSync] Skip audit sync: deptId is null");
            return;
        }
        // 审计日志通常不更新历史记录；此处仅记录待同步内容，并净化外部输入防止日志伪造。
        log.debug("[DeptSync] Would update audit logs for dept: {}, name: {}",
                deptId, LogUtils.sanitizeForLog(deptName));
    }

    /**
     * 同步部门信息到 {@code db_approval}（占位实现）。
     *
     * @param deptId   部门 ID
     * @param deptName 部门名称
     */
    @DS("approval")
    @Transactional(rollbackFor = Exception.class)
    public void syncToApprovalDb(UUID deptId, String deptName) {
        if (deptId == null) {
            log.warn("[DeptSync] Skip approval sync: deptId is null");
            return;
        }
        log.debug("[DeptSync] Would update approval records for dept: {}, name: {}",
                deptId, LogUtils.sanitizeForLog(deptName));
    }
}
