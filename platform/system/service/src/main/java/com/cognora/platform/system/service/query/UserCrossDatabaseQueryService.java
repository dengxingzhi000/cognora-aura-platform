package com.cognora.platform.system.service.query;

import com.cognora.platform.common.constant.DataScopeConstants;
import com.cognora.platform.common.data.rw.annotation.Slave;
import com.cognora.platform.system.domain.entity.SysUser;
import com.cognora.platform.system.mapper.SysUserMapper;
import com.cognora.platform.system.mapper.SysUserRoleMapper;
import io.micrometer.core.annotation.Timed;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;

/**
 * 用户跨库查询服务。
 *
 * <p>负责用户相关的跨库聚合查询，涉及以下数据源：</p>
 * <ul>
 *   <li>{@code db_user}：用户基本信息与部门用户数统计（{@link SysUserMapper}）</li>
 *   <li>{@code db_permission}：用户角色、权限、数据范围与审批额度（{@link SysUserRoleMapper}）</li>
 * </ul>
 *
 * <p>所有方法均为只读查询，通过 {@link Slave} 路由至从库；入参为空或查询结果缺失时返回空集合、
 * {@code 0}、{@code false} 或 {@link BigDecimal#ZERO}。带缓存的方法复用统一的缓存键约定，
 * 键格式与 {@code UserAuthorizationCacheEvictor} 保持一致，不可随意变更。</p>
 *
 * @author Deng
 * @since 2025-01-16
 */
@Service
@RequiredArgsConstructor
public class UserCrossDatabaseQueryService {

    private static final String TIMED_METRIC = "cross_db_query";
    private static final String TIMED_TAG_METHOD = "method";
    private static final String USER_COUNT_KEY = "user_count";

    private final SysUserMapper userMapper;
    private final SysUserRoleMapper userRoleMapper;

    /**
     * 获取用户基本信息。
     *
     * <p>替代 {@code SysUserMapper.selectById}；跨库查询：{@code db_user.sys_user}。</p>
     *
     * @param userId 用户 ID
     * @return 用户实体；参数为空或用户不存在时返回 {@code null}
     */
    @Slave
    @Timed(value = TIMED_METRIC, extraTags = {TIMED_TAG_METHOD, "getUserBasicInfo"})
    public SysUser getUserBasicInfo(UUID userId) {
        if (userId == null) {
            return null;
        }
        return userMapper.selectById(userId);
    }

    /**
     * 批量获取用户基本信息。
     *
     * <p>替代 {@code SysUserMapper.selectBasicInfoByIds}，单次查询避免 N+1；
     * 跨库查询：{@code db_user.sys_user}。</p>
     *
     * @param userIds 用户 ID 列表（自动忽略 {@code null} 并去重）
     * @return 用户实体列表；无有效数据时返回空列表
     */
    @Slave
    @Timed(value = TIMED_METRIC, extraTags = {TIMED_TAG_METHOD, "getUserBasicInfoBatch"})
    public List<SysUser> getUserBasicInfoBatch(List<UUID> userIds) {
        List<UUID> distinctIds = QuerySupport.normalizeIds(userIds);
        if (distinctIds.isEmpty()) {
            return Collections.emptyList();
        }
        List<SysUser> users = userMapper.selectBasicInfoByIds(distinctIds);
        return users == null ? Collections.emptyList() : users;
    }

    /**
     * 批量获取用户基本信息，并以用户 ID 建索引。
     *
     * @param userIds 用户 ID 列表
     * @return 用户 ID 到用户实体的映射；重复 ID 保留首次出现的用户
     */
    @Slave
    public Map<UUID, SysUser> getUserBasicInfoMap(List<UUID> userIds) {
        List<SysUser> users = getUserBasicInfoBatch(userIds);
        Map<UUID, SysUser> result = new HashMap<>();
        for (SysUser user : users) {
            if (user != null && user.getId() != null) {
                result.putIfAbsent(user.getId(), user);
            }
        }
        return result;
    }

    /**
     * 查询用户角色（含角色名称）。
     *
     * <p>替代 {@code SysUserRoleMapper.findUserRolesWithNames}；跨库查询：{@code db_permission}。</p>
     *
     * @param userId 用户 ID
     * @return 角色列表（包含 {@code id}、{@code code}、{@code name} 字段）
     */
    @Slave
    @Timed(value = TIMED_METRIC, extraTags = {TIMED_TAG_METHOD, "findUserRolesWithNames"})
    // 不能与 getUserRoles 共用 "userRoles" 缓存：后者缓存的是 Set<String>，
    // 同一 key 命中后转换成 List<Map> 会抛 ClassCastException。
    @Cacheable(value = "userRolesWithNames", key = "#userId", unless = "#result.isEmpty()")
    public List<Map<String, Object>> findUserRolesWithNames(UUID userId) {
        if (userId == null) {
            return Collections.emptyList();
        }
        List<Map<String, Object>> roles = userRoleMapper.findUserRolesWithNames(userId);
        return roles == null ? Collections.emptyList() : Collections.unmodifiableList(new ArrayList<>(roles));
    }

    /**
     * 批量查询用户角色（含角色 ID、编码、名称）。
     *
     * <p>用户列表一次查询即可，避免逐用户查询角色造成的 N+1 问题；
     * 跨库查询：{@code db_permission}。</p>
     *
     * @param userIds 用户 ID 列表（自动忽略 {@code null} 并去重）
     * @return 用户 ID 到角色行列表的映射；无角色数据时返回空 Map
     */
    @Slave
    @Timed(value = TIMED_METRIC, extraTags = {TIMED_TAG_METHOD, "findUserRolesWithNamesByUserIds"})
    public Map<UUID, List<Map<String, Object>>> findUserRolesWithNamesByUserIds(List<UUID> userIds) {
        List<UUID> distinctIds = QuerySupport.normalizeIds(userIds);
        if (distinctIds.isEmpty()) {
            return Collections.emptyMap();
        }

        List<Map<String, Object>> rows = userRoleMapper.findUserRolesWithNamesByUserIds(distinctIds);
        if (rows == null || rows.isEmpty()) {
            return Collections.emptyMap();
        }

        Map<UUID, List<Map<String, Object>>> result = new HashMap<>();
        for (Map<String, Object> row : rows) {
            if (row == null) {
                continue;
            }
            UUID id = QuerySupport.toUuid(row.get("user_id"));
            if (id != null) {
                result.computeIfAbsent(id, key -> new ArrayList<>()).add(row);
            }
        }
        return result;
    }

    /**
     * 查询用户的有效角色编码集合。
     *
     * <p>替代 {@code SysUserRoleMapper.findRoleCodesByUserId}；跨库查询：{@code db_permission}。</p>
     *
     * @param userId 用户 ID
     * @return 角色编码集合；无数据时返回空集合
     */
    @Slave
    @Timed(value = TIMED_METRIC, extraTags = {TIMED_TAG_METHOD, "findRoleCodesByUserId"})
    @Cacheable(value = "userRoleCodes", key = "#userId", unless = "#result.isEmpty()")
    public Set<String> findRoleCodesByUserId(UUID userId) {
        if (userId == null) {
            return Collections.emptySet();
        }
        Set<String> roleCodes = userRoleMapper.findRoleCodesByUserId(userId);
        return roleCodes == null ? Collections.emptySet() : Collections.unmodifiableSet(new HashSet<>(roleCodes));
    }

    /**
     * 获取用户最大角色等级。
     *
     * <p>用于角色授权时的权限检查（只能分配不高于自己的角色）；
     * 跨库查询：{@code db_permission}。</p>
     *
     * @param userId 用户 ID
     * @return 最大角色等级（{@code role_level} 最小值，值越小权限越高）；用户无角色时返回 {@code null}
     */
    @Slave
    @Timed(value = TIMED_METRIC, extraTags = {TIMED_TAG_METHOD, "getUserMaxRoleLevel"})
    public Integer getUserMaxRoleLevel(UUID userId) {
        if (userId == null) {
            return null;
        }
        return userRoleMapper.getUserMaxRoleLevel(userId);
    }

    /**
     * 统计用户有效角色数。
     *
     * <p>替代 {@code SysUserRoleMapper.countUserRoles}；跨库查询：{@code db_permission}。</p>
     *
     * @param userId 用户 ID
     * @return 有效角色数；参数为空或结果为 {@code null} 时返回 {@code 0}
     */
    @Slave
    public Integer countUserRoles(UUID userId) {
        return getCountOrDefault(userId, userRoleMapper::countUserRoles);
    }

    /**
     * 查询用户权限编码集合。
     *
     * <p>替代 {@code SysUserRoleMapper.findPermissionCodesByUserId}；跨库查询：{@code db_permission}。</p>
     *
     * @param userId 用户 ID
     * @return 权限编码集合；无数据时返回空集合
     */
    @Slave
    @Timed(value = TIMED_METRIC, extraTags = {TIMED_TAG_METHOD, "findPermissionCodesByUserId"})
    @Cacheable(value = "userPermissionCodes", key = "#userId", unless = "#result.isEmpty()")
    public Set<String> findPermissionCodesByUserId(UUID userId) {
        if (userId == null) {
            return Collections.emptySet();
        }
        Set<String> permissionCodes = userRoleMapper.findPermissionCodesByUserId(userId);
        return permissionCodes == null ? Collections.emptySet()
                : Collections.unmodifiableSet(new HashSet<>(permissionCodes));
    }

    /**
     * 获取用户数据权限范围（数值码）。
     *
     * <p>替代 {@code SysUserRoleMapper.getUserDataScope}；跨库查询：{@code db_permission}。
     * 取用户所有角色中权限范围最大的（最小数值码），缺失时按最严格的
     * {@link DataScopeConstants#SCOPE_DEFAULT}（仅本人）处理。</p>
     *
     * @param userId 用户 ID
     * @return 数据权限数值码（1-全部、2-自定义、3-本部门、4-本部门及子部门、5-仅本人）
     */
    @Slave
    @Timed(value = TIMED_METRIC, extraTags = {TIMED_TAG_METHOD, "getUserDataScope"})
    // 数值码值（1-5）与 PermissionQueryServiceImpl 的 String 枚举共用 "userDataScope" 缓存区。
    // 这里刻意使用 "scope:<userId>" 而非裸 userId：后者由 String 枚举占用，同键不同型会触发
    // ClassCastException。该键由本方法唯一负责写入。
    @Cacheable(value = "userDataScope", key = "'scope:' + #userId")
    public Integer getUserDataScope(UUID userId) {
        if (userId == null) {
            return DataScopeConstants.SCOPE_DEFAULT;
        }
        Integer dataScope = userRoleMapper.getUserDataScope(userId);
        return dataScope != null ? dataScope : DataScopeConstants.SCOPE_DEFAULT;
    }

    /**
     * 获取用户最大审批额度。
     *
     * <p>替代 {@code SysUserRoleMapper.getMaxApprovalAmount}；跨库查询：{@code db_permission}。</p>
     *
     * @param userId 用户 ID
     * @return 最大审批额度；参数为空或用户无有效角色时返回 {@link BigDecimal#ZERO}
     */
    @Slave
    public BigDecimal getMaxApprovalAmount(UUID userId) {
        if (userId == null) {
            return BigDecimal.ZERO;
        }
        BigDecimal amount = userRoleMapper.getMaxApprovalAmount(userId);
        return amount != null ? amount : BigDecimal.ZERO;
    }

    /**
     * 检查用户是否拥有指定的临时角色。
     *
     * <p>替代 {@code SysUserRoleMapper.hasTemporaryRole}；跨库查询：{@code db_permission}。</p>
     *
     * @param userId 用户 ID
     * @param roleId 角色 ID
     * @return 是否拥有该临时角色
     */
    @Slave
    public boolean hasTemporaryRole(UUID userId, UUID roleId) {
        if (userId == null || roleId == null) {
            return false;
        }
        return userRoleMapper.hasTemporaryRole(userId, roleId);
    }

    /**
     * 查询用户的临时角色列表。
     *
     * <p>替代 {@code SysUserRoleMapper.findTemporaryRolesByUserId}；跨库查询：{@code db_permission}。</p>
     *
     * @param userId 用户 ID
     * @return 临时角色列表；无数据时返回空列表
     */
    @Slave
    @Cacheable(value = "userTemporaryRoles", key = "#userId", unless = "#result.isEmpty()")
    public List<Map<String, Object>> findTemporaryRolesByUserId(UUID userId) {
        if (userId == null) {
            return Collections.emptyList();
        }
        List<Map<String, Object>> roles = userRoleMapper.findTemporaryRolesByUserId(userId);
        return roles == null ? Collections.emptyList() : Collections.unmodifiableList(new ArrayList<>(roles));
    }

    /**
     * 统计用户临时角色数。
     *
     * <p>替代 {@code SysUserRoleMapper.countTemporaryRoles}；跨库查询：{@code db_permission}。</p>
     *
     * @param userId 用户 ID
     * @return 临时角色数；参数为空或结果为 {@code null} 时返回 {@code 0}
     */
    @Slave
    public Integer countTemporaryRoles(UUID userId) {
        return getCountOrDefault(userId, userRoleMapper::countTemporaryRoles);
    }

    /**
     * 统计用户即将过期的角色数。
     *
     * <p>替代 {@code SysUserRoleMapper.countExpiringRoles}；跨库查询：{@code db_permission}。</p>
     *
     * @param userId 用户 ID
     * @param days   提前统计的天数
     * @return 即将过期的角色数；参数无效或结果为 {@code null} 时返回 {@code 0}
     */
    @Slave
    public Integer countExpiringRoles(UUID userId, Integer days) {
        if (days == null || days < 0) {
            return 0;
        }
        return getCountOrDefault(userId, uid -> userRoleMapper.countExpiringRoles(uid, days));
    }

    /**
     * 统计指定部门的用户数。
     *
     * <p>跨库查询：{@code db_user.sys_user}。</p>
     *
     * @param deptId 部门 ID
     * @return 用户数；参数为空时返回 {@code 0}
     */
    @Slave
    public int countUsersByDeptId(UUID deptId) {
        if (deptId == null) {
            return 0;
        }
        return userMapper.countUsersByDeptId(deptId);
    }

    /**
     * 批量统计指定部门的用户数。
     *
     * <p>单次 SQL 聚合避免 N+1 查询；跨库查询：{@code db_user.sys_user}。</p>
     *
     * @param deptIds 部门 ID 列表（自动忽略 {@code null} 并去重）
     * @return 部门 ID 到用户数的映射；无有效数据时返回空 Map，未命中部门不计入结果
     */
    @Slave
    public Map<UUID, Integer> countUsersByDeptIds(List<UUID> deptIds) {
        List<UUID> distinctIds = QuerySupport.normalizeIds(deptIds);
        if (distinctIds.isEmpty()) {
            return Collections.emptyMap();
        }

        Map<UUID, Map<String, Object>> raw = userMapper.countUsersByDeptIds(distinctIds);
        if (raw == null || raw.isEmpty()) {
            return Collections.emptyMap();
        }

        Map<UUID, Integer> result = new HashMap<>();
        raw.forEach((deptId, row) -> {
            if (deptId != null) {
                result.put(deptId, row == null ? 0 : QuerySupport.toInt(row.get(USER_COUNT_KEY)));
            }
        });
        return result;
    }

    // ==================== 私有辅助方法 ====================

    /** 通用计数查询，统一处理空入参和 {@code null} 返回值。 */
    private Integer getCountOrDefault(UUID userId, Function<UUID, Integer> countFunction) {
        if (userId == null) {
            return 0;
        }
        Integer count = countFunction.apply(userId);
        return count != null ? count : 0;
    }

}
