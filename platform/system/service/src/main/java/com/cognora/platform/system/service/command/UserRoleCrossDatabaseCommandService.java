package com.cognora.platform.system.service.command;

import com.cognora.platform.common.data.rw.annotation.Master;
import com.cognora.platform.common.tenant.TenantValidationUtil;
import com.cognora.platform.system.mapper.SysUserRoleMapper;
import io.micrometer.core.annotation.Timed;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * 用户角色跨库命令服务。
 *
 * <p>负责用户与角色关联（{@code db_permission.sys_user_role}）的写操作，取代业务服务中
 * 直接调用 {@link SysUserRoleMapper} 的旧写法。所有写操作通过 {@link Master} 路由到主库。</p>
 *
 * <p>约定：</p>
 * <ul>
 *   <li><b>租户校验</b>：每个写方法在落库前都会校验租户上下文，缺失时抛出
 *       {@code BusinessException(TENANT_CONTEXT_MISSING)}。租户拦截器在租户上下文缺失时会
 *       直接跳过 {@code tenant_id} 过滤，因此不能依赖拦截器兜底，否则会写出跨租户数据。</li>
 *   <li><b>入参缺失</b>：不做任何写操作并返回 {@code 0}，同时记录 WARN 日志，
 *       便于定位调用方的参数问题；返回值 {@code 0} 表示"没有写入任何行"。</li>
 *   <li><b>角色 ID 归一化</b>：批量写入前剔除 {@code null} 与重复的角色 ID，避免写入
 *       {@code role_id IS NULL} 的脏数据或重复授权。</li>
 *   <li><b>事务边界</b>：由调用方的 {@code @DSTransactional} 管理；本类不再开启 Spring 事务，
 *       否则连接会被绑定到主库，导致后续 {@code @DS("permission")} 无法切换数据源。</li>
 * </ul>
 *
 * @author Deng
 * @since 2025-01-16
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class UserRoleCrossDatabaseCommandService {

    private static final String TIMED_METRIC = "cross_db_command";
    private static final String TIMED_TAG_METHOD = "method";

    private final SysUserRoleMapper userRoleMapper;

    /**
     * 批量插入用户角色关联（常规授权）。
     *
     * <p>替代 {@code SysUserRoleMapper.batchInsert}；跨库操作：{@code db_permission}。</p>
     *
     * @param userId   用户 ID
     * @param roleIds  角色 ID 列表（写入前自动剔除 {@code null} 与重复项）
     * @param createBy 创建人 ID；未知操作者时允许为 {@code null}
     * @return 写入的行数；参数缺失或无有效角色时返回 {@code 0}
     */
    // 事务边界由调用方的 @DSTransactional 管理；这里再开 Spring 事务会把连接绑到主库，
    // 造成后续 @DS("permission") 无法切换。
    @Master(reason = "Write operation must use master database")
    @Timed(value = TIMED_METRIC, extraTags = {TIMED_TAG_METHOD, "batchInsertUserRoles"})
    public int batchInsertUserRoles(UUID userId, List<UUID> roleIds, UUID createBy) {
        List<UUID> effectiveRoleIds = normalizeRoleIds(userId, roleIds);
        if (effectiveRoleIds.isEmpty()) {
            return 0;
        }
        UUID tenantId = TenantValidationUtil.getRequiredTenantId();
        log.debug("批量写入用户角色: userId={}, roleCount={}", userId, effectiveRoleIds.size());
        return userRoleMapper.batchInsert(userId, effectiveRoleIds, createBy, tenantId);
    }

    /**
     * 批量插入临时用户角色关联。
     *
     * <p>替代 {@code SysUserRoleMapper.batchInsertTemporary}；跨库操作：{@code db_permission}。</p>
     *
     * @param userId        用户 ID
     * @param roleIds       角色 ID 列表（写入前自动剔除 {@code null} 与重复项）
     * @param effectiveTime 生效时间；为 {@code null} 时表示立即生效
     * @param expireTime    过期时间；为 {@code null} 时表示不过期
     * @param createBy      创建人 ID；未知操作者时允许为 {@code null}
     * @return 写入的行数；参数缺失或无有效角色时返回 {@code 0}
     */
    @Master(reason = "Write operation must use master database")
    @Timed(value = TIMED_METRIC, extraTags = {TIMED_TAG_METHOD, "batchInsertTemporaryUserRoles"})
    public int batchInsertTemporaryUserRoles(UUID userId, List<UUID> roleIds,
                                              LocalDateTime effectiveTime,
                                              LocalDateTime expireTime,
                                              UUID createBy) {
        List<UUID> effectiveRoleIds = normalizeRoleIds(userId, roleIds);
        if (effectiveRoleIds.isEmpty()) {
            return 0;
        }
        UUID tenantId = TenantValidationUtil.getRequiredTenantId();
        log.debug("批量写入临时用户角色: userId={}, roleCount={}, expireTime={}",
                userId, effectiveRoleIds.size(), expireTime);
        return userRoleMapper.batchInsertTemporary(userId, effectiveRoleIds, effectiveTime, expireTime,
                createBy, tenantId);
    }

    /**
     * 删除用户的全部角色关联。
     *
     * <p>替代 {@code SysUserRoleMapper.deleteByUserId}；跨库操作：{@code db_permission}。
     * 租户过滤由拦截器追加的 {@code tenant_id} 条件完成。</p>
     *
     * @param userId 用户 ID
     * @return 删除的行数；用户 ID 缺失时返回 {@code 0}
     */
    @Master(reason = "Write operation must use master database")
    @Timed(value = TIMED_METRIC, extraTags = {TIMED_TAG_METHOD, "deleteUserRoles"})
    public int deleteUserRoles(UUID userId) {
        if (userId == null) {
            log.warn("跳过用户角色删除：缺少 userId");
            return 0;
        }
        requireTenantContext();
        log.debug("删除用户全部角色: userId={}", userId);
        return userRoleMapper.deleteByUserId(userId);
    }

    /**
     * 延长临时角色有效期。
     *
     * <p>替代 {@code SysUserRoleMapper.extendTemporaryRole}；跨库操作：{@code db_permission}。
     * 仅对尚未过期且带过期时间的临时角色生效。</p>
     *
     * @param userId        用户 ID
     * @param roleId        角色 ID
     * @param newExpireTime 新的过期时间
     * @return 更新的行数；参数缺失或角色不存在/已过期时返回 {@code 0}
     */
    @Master(reason = "Write operation must use master database")
    @Timed(value = TIMED_METRIC, extraTags = {TIMED_TAG_METHOD, "extendTemporaryRole"})
    public int extendTemporaryRole(UUID userId, UUID roleId, LocalDateTime newExpireTime) {
        if (userId == null || roleId == null || newExpireTime == null) {
            log.warn("跳过临时角色延期：参数不完整 userId={}, roleId={}, newExpireTime={}",
                    userId, roleId, newExpireTime);
            return 0;
        }
        requireTenantContext();
        log.debug("延期临时角色: userId={}, roleId={}, newExpireTime={}",
                userId, roleId, newExpireTime);
        return userRoleMapper.extendTemporaryRole(userId, roleId, newExpireTime);
    }

    /**
     * 终止临时角色（立即失效）。
     *
     * <p>替代 {@code SysUserRoleMapper.terminateTemporaryRole}；跨库操作：{@code db_permission}。
     * 仅对尚未过期且带过期时间的临时角色生效。</p>
     *
     * @param userId 用户 ID
     * @param roleId 角色 ID
     * @return 更新的行数；参数缺失或角色不存在/已过期时返回 {@code 0}
     */
    @Master(reason = "Write operation must use master database")
    @Timed(value = TIMED_METRIC, extraTags = {TIMED_TAG_METHOD, "terminateTemporaryRole"})
    public int terminateTemporaryRole(UUID userId, UUID roleId) {
        if (userId == null || roleId == null) {
            log.warn("跳过临时角色终止：参数不完整 userId={}, roleId={}", userId, roleId);
            return 0;
        }
        requireTenantContext();
        log.debug("终止临时角色: userId={}, roleId={}", userId, roleId);
        return userRoleMapper.terminateTemporaryRole(userId, roleId);
    }

    /**
     * 校验租户上下文。
     *
     * <p>租户拦截器在租户上下文缺失时会直接跳过 {@code tenant_id} 过滤，写操作必须在此显式
     * 拦截，否则删除/延期/终止会作用到其他租户的数据上。</p>
     */
    private void requireTenantContext() {
        TenantValidationUtil.getRequiredTenantId();
    }

    /**
     * 归一化待写入的角色 ID：剔除 {@code null} 与重复项，并保持原有顺序。
     *
     * <p>批量插入的 SQL 直接把列表元素绑定到 {@code role_id}，未过滤的 {@code null} 会写入
     * {@code role_id IS NULL} 的脏数据，重复项则会产生重复授权。</p>
     *
     * @param userId  用户 ID；缺失时不做任何写入
     * @param roleIds 角色 ID 列表
     * @return 可安全写入的角色 ID 列表；无有效角色时返回空列表
     */
    private List<UUID> normalizeRoleIds(UUID userId, List<UUID> roleIds) {
        if (userId == null) {
            log.warn("跳过用户角色写入：缺少 userId");
            return Collections.emptyList();
        }
        if (roleIds == null || roleIds.isEmpty()) {
            return Collections.emptyList();
        }

        Set<UUID> distinctRoleIds = new LinkedHashSet<>();
        int droppedCount = 0;
        for (UUID roleId : roleIds) {
            if (roleId == null) {
                droppedCount++;
                continue;
            }
            if (!distinctRoleIds.add(roleId)) {
                droppedCount++;
            }
        }
        if (droppedCount > 0) {
            log.warn("角色列表包含 {} 个无效或重复的角色 ID，已在写入前剔除: userId={}",
                    droppedCount, userId);
        }
        return new ArrayList<>(distinctRoleIds);
    }
}
