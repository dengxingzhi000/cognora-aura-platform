package com.cognora.platform.system.service.query;

import com.cognora.platform.common.data.rw.annotation.Slave;
import com.cognora.platform.system.domain.entity.SysUser;
import com.cognora.platform.system.mapper.SysDeptMapper;
import com.cognora.platform.system.mapper.SysRoleDeptMapper;
import com.cognora.platform.system.mapper.SysRoleMapper;
import com.cognora.platform.system.mapper.SysUserMapper;
import com.cognora.platform.system.mapper.SysUserRoleMapper;
import io.micrometer.core.annotation.Timed;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * 角色跨库查询服务。
 *
 * <p>负责角色相关的跨库聚合查询，涉及以下数据源：</p>
 * <ul>
 *   <li>{@code db_permission}：角色等级、归属租户、角色用户/部门关联、角色过期信息
 *       （{@link SysRoleMapper}、{@link SysUserRoleMapper}、{@link SysRoleDeptMapper}）</li>
 *   <li>{@code db_user}：用户基本信息（{@link SysUserMapper}）</li>
 *   <li>{@code db_org}：部门层级递归（{@link SysDeptMapper}）</li>
 * </ul>
 *
 * <p>所有方法均为只读查询，通过 {@link Slave} 路由至从库；入参为空或查询结果缺失时返回
 * 空集合或 {@code null}。</p>
 *
 * @author Deng
 * @since 2025-01-16
 */
@Service
@RequiredArgsConstructor
public class RoleCrossDatabaseQueryService {

    private static final String TIMED_METRIC = "cross_db_query";
    private static final String TIMED_TAG_METHOD = "method";
    private static final int STATUS_ACTIVE = 1;

    private final SysRoleMapper roleMapper;
    private final SysUserRoleMapper userRoleMapper;
    private final SysRoleDeptMapper roleDeptMapper;
    private final SysUserMapper userMapper;
    private final SysDeptMapper deptMapper;

    /**
     * 获取角色等级。
     *
     * <p>用于角色授权时的权限检查；跨库查询：{@code db_permission}。</p>
     *
     * @param roleId 角色 ID
     * @return 角色等级（{@code role_level}）；参数为空或角色不存在时返回 {@code null}
     */
    @Slave
    @Timed(value = TIMED_METRIC, extraTags = {TIMED_TAG_METHOD, "getRoleLevel"})
    public Integer getRoleLevel(UUID roleId) {
        if (roleId == null) {
            return null;
        }
        return roleMapper.getRoleLevel(roleId);
    }

    /**
     * 获取角色所属的租户 ID。
     *
     * <p>用于角色授权时验证角色归属（只能分配本租户或平台角色）；
     * 跨库查询：{@code db_permission}。</p>
     *
     * @param roleId 角色 ID
     * @return 租户 ID；{@code null} 表示平台角色
     */
    @Slave
    @Timed(value = TIMED_METRIC, extraTags = {TIMED_TAG_METHOD, "getRoleTenantId"})
    public UUID getRoleTenantId(UUID roleId) {
        if (roleId == null) {
            return null;
        }
        return roleMapper.getRoleTenantId(roleId);
    }

    /**
     * 根据角色编码查询最早创建的有效用户 ID。
     *
     * <p>依次查询 {@code db_permission} 获取角色 ID 与关联用户 ID，再到 {@code db_user}
     * 批量筛选状态为启用（{@code status = 1}）的用户，取创建时间最早的一个；
     * 创建时间缺失的用户排在最后，避免排序时抛异常。</p>
     *
     * @param roleCode 角色编码
     * @return 最早创建的有效用户 ID；无匹配角色或有效用户时返回 {@code null}
     */
    @Slave
    @Timed(value = TIMED_METRIC, extraTags = {TIMED_TAG_METHOD, "findFirstUserIdByRoleCode"})
    public UUID findFirstUserIdByRoleCode(String roleCode) {
        if (!StringUtils.hasText(roleCode)) {
            return null;
        }

        UUID roleId = roleMapper.findIdByRoleCode(roleCode.trim());
        if (roleId == null) {
            return null;
        }

        List<UUID> userIds = userRoleMapper.findUserIdsByRoleId(roleId);
        List<UUID> distinctUserIds = QuerySupport.normalizeIds(userIds);
        if (distinctUserIds.isEmpty()) {
            return null;
        }

        List<SysUser> users = userMapper.selectBasicInfoByIds(distinctUserIds);
        if (users == null || users.isEmpty()) {
            return null;
        }
        return users.stream()
                .filter(Objects::nonNull)
                .filter(u -> Integer.valueOf(STATUS_ACTIVE).equals(u.getStatus()))
                .min(Comparator.comparing(SysUser::getCreateTime,
                        Comparator.nullsLast(Comparator.naturalOrder())))
                .map(SysUser::getId)
                .orElse(null);
    }

    /**
     * 获取角色可访问的部门 ID 列表（递归包含子部门）。
     *
     * <p>替代 {@code SysRoleDeptMapper.findAccessibleDeptIds}，合并两类关联：</p>
     * <ol>
     *   <li>{@code db_permission} 中不需要递归的直接部门；</li>
     *   <li>需要递归的部门，经 {@code db_org} 递归查询其自身与所有子部门。</li>
     * </ol>
     *
     * @param roleId 角色 ID
     * @return 可访问的部门 ID 列表（去重，先直接部门后递归部门）；无数据时返回空列表
     */
    @Slave
    @Timed(value = TIMED_METRIC, extraTags = {TIMED_TAG_METHOD, "findAccessibleDeptIds"})
    public List<UUID> findAccessibleDeptIds(UUID roleId) {
        if (roleId == null) {
            return Collections.emptyList();
        }

        Set<UUID> result = new LinkedHashSet<>();

        List<UUID> directDeptIds = roleDeptMapper.findDeptIdsWithoutChildren(roleId);
        addIfPresent(result, directDeptIds);

        List<UUID> deptIdsWithChildren = QuerySupport.normalizeIds(roleDeptMapper.findDeptIdsWithChildren(roleId));
        if (!deptIdsWithChildren.isEmpty()) {
            List<UUID> allChildDepts = deptMapper.selectDeptsAndChildren(deptIdsWithChildren);
            addIfPresent(result, allChildDepts);
        }

        return new ArrayList<>(result);
    }

    /**
     * 查询即将过期的角色（包含用户信息）。
     *
     * <p>替代 {@code SysUserMapper.findExpiringRoles}；跨库查询 {@code db_permission}
     * 与 {@code db_user}，补充 {@code username} 与 {@code email} 字段。</p>
     *
     * @param days 提前统计的天数，必须大于 0
     * @return 即将过期的角色信息列表；参数无效或无数据时返回空列表
     */
    @Slave
    @Timed(value = TIMED_METRIC, extraTags = {TIMED_TAG_METHOD, "findExpiringRolesWithUserInfo"})
    public List<Map<String, Object>> findExpiringRolesWithUserInfo(Integer days) {
        if (days == null || days <= 0) {
            return Collections.emptyList();
        }
        List<Map<String, Object>> expiringRoles = userRoleMapper.findExpiringRolesForNotification(days);
        return enrichRolesWithUserInfo(expiringRoles, true);
    }

    /**
     * 查询已过期的角色（包含用户信息）。
     *
     * <p>替代 {@code SysUserMapper.findExpiredRoles}；跨库查询 {@code db_permission}
     * 与 {@code db_user}，仅补充 {@code username} 字段（不含邮箱）。</p>
     *
     * @return 已过期的角色信息列表；无数据时返回空列表
     */
    @Slave
    @Timed(value = TIMED_METRIC, extraTags = {TIMED_TAG_METHOD, "findExpiredRolesWithUserInfo"})
    public List<Map<String, Object>> findExpiredRolesWithUserInfo() {
        List<Map<String, Object>> expiredRoles = userRoleMapper.findExpiredRolesForCleanup();
        return enrichRolesWithUserInfo(expiredRoles, false);
    }

    /** 为角色列表批量补充用户信息，不修改传入的行对象。 */
    private List<Map<String, Object>> enrichRolesWithUserInfo(List<Map<String, Object>> roles,
                                                              boolean includeEmail) {
        if (roles == null || roles.isEmpty()) {
            return Collections.emptyList();
        }

        Set<UUID> userIds = new LinkedHashSet<>();
        for (Map<String, Object> role : roles) {
            if (role != null) {
                UUID userId = QuerySupport.toUuid(role.get("user_id"));
                if (userId != null) {
                    userIds.add(userId);
                }
            }
        }

        Map<UUID, SysUser> userMap = loadUsers(userIds);
        List<Map<String, Object>> result = new ArrayList<>(roles.size());
        for (Map<String, Object> role : roles) {
            Map<String, Object> enriched = role != null ? new HashMap<>(role) : new HashMap<>();
            SysUser user = userMap.get(QuerySupport.toUuid(role == null ? null : role.get("user_id")));
            if (user != null) {
                enriched.put("username", user.getUsername());
                if (includeEmail) {
                    enriched.put("email", user.getEmail());
                }
            }
            result.add(enriched);
        }
        return result;
    }

    private Map<UUID, SysUser> loadUsers(Set<UUID> userIds) {
        if (userIds.isEmpty()) {
            return Collections.emptyMap();
        }
        List<SysUser> users = userMapper.selectBasicInfoByIds(new ArrayList<>(userIds));
        if (users == null || users.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<UUID, SysUser> result = new HashMap<>();
        for (SysUser user : users) {
            if (user != null && user.getId() != null) {
                result.putIfAbsent(user.getId(), user);
            }
        }
        return result;
    }

    private static void addIfPresent(Set<UUID> target, List<UUID> ids) {
        if (ids != null) {
            for (UUID id : ids) {
                if (id != null) {
                    target.add(id);
                }
            }
        }
    }

}
