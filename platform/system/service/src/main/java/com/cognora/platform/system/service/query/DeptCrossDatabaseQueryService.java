package com.cognora.platform.system.service.query;

import com.cognora.platform.common.constant.DataScopeConstants;
import com.cognora.platform.common.data.rw.annotation.Slave;
import com.cognora.platform.common.dto.dept.DeptDTO;
import com.cognora.platform.system.domain.entity.SysDept;
import com.cognora.platform.system.domain.entity.SysUser;
import com.cognora.platform.system.mapper.SysDeptMapper;
import com.cognora.platform.system.mapper.SysUserMapper;
import com.cognora.platform.system.mapper.SysUserRoleMapper;
import io.micrometer.core.annotation.Timed;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * 部门跨库查询服务。
 *
 * <p>负责部门相关的跨库聚合查询，涉及以下数据源：</p>
 * <ul>
 *   <li>{@code db_org}：部门基础信息与层级关系（{@link SysDeptMapper}）</li>
 *   <li>{@code db_user}：用户基本信息及部门用户数统计（{@link SysUserMapper}）</li>
 *   <li>{@code db_permission}：用户数据权限范围（{@link SysUserRoleMapper}）</li>
 * </ul>
 *
 * <p>所有方法均为只读查询，通过 {@link Slave} 路由至从库；入参为空或查询结果缺失时返回空集合、
 * {@code 0} 或 {@code false}，数据权限判断遵循「失败即拒绝」原则。</p>
 *
 * @author Deng
 * @since 2025-01-16
 */
@Service
@RequiredArgsConstructor
public class DeptCrossDatabaseQueryService {

    private static final String TIMED_METRIC = "cross_db_query";
    private static final String TIMED_TAG_METHOD = "method";
    private static final String USER_COUNT_KEY = "user_count";

    private final SysDeptMapper deptMapper;
    private final SysUserMapper userMapper;
    private final SysUserRoleMapper userRoleMapper;

    /**
     * 查询部门列表（包含负责人姓名）。
     *
     * <p>替代 {@code SysDeptMapper.selectDeptTree}，通过批量查询避免逐部门查询负责人造成的 N+1 问题：</p>
     * <ol>
     *   <li>从 {@code db_org} 查询全部部门；</li>
     *   <li>汇总非空的负责人 ID，一次性从 {@code db_user} 批量查询负责人姓名；</li>
     *   <li>将部门字段与负责人姓名组装为 {@link DeptDTO} 列表返回（扁平结构，不构建树形嵌套）。</li>
     * </ol>
     *
     * @return 部门 DTO 列表；无部门数据时返回空列表，负责人不存在时 {@code leaderName} 为 {@code null}
     */
    @Slave
    @Timed(value = TIMED_METRIC, extraTags = {TIMED_TAG_METHOD, "selectDeptTree"})
    public List<DeptDTO> selectDeptTree() {
        List<SysDept> depts = deptMapper.selectDeptList();
        if (depts == null || depts.isEmpty()) {
            return Collections.emptyList();
        }

        Set<UUID> leaderIds = depts.stream()
                .map(SysDept::getLeaderId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());

        Map<UUID, String> leaderNameMap = loadLeaderNames(leaderIds);

        return depts.stream()
                .map(dept -> toDeptDTO(dept, leaderNameMap))
                .toList();
    }

    /**
     * 获取指定部门的负责人 ID。
     *
     * <p>替代 {@code SysDeptMapper.getLeaderId}；跨库查询：{@code db_org.sys_dept}。</p>
     *
     * @param deptId 部门 ID
     * @return 负责人 ID；参数为空或部门不存在时返回 {@code null}
     */
    @Slave
    public UUID getDeptLeaderId(UUID deptId) {
        if (deptId == null) {
            return null;
        }
        return deptMapper.getLeaderId(deptId);
    }

    /**
     * 查询用户所属部门及其所有子部门 ID。
     *
     * <p>替代 {@code SysUserMapper.findUserDeptAndChildren}，分两步跨库查询：</p>
     * <ol>
     *   <li>从 {@code db_user.sys_user} 获取用户所属部门 ID；</li>
     *   <li>从 {@code db_org.sys_dept} 递归查询该部门及全部子部门 ID。</li>
     * </ol>
     *
     * @param userId 用户 ID
     * @return 部门及子部门 ID 列表；参数为空、用户无部门或查询无结果时返回空列表
     */
    @Slave
    @Timed(value = TIMED_METRIC, extraTags = {TIMED_TAG_METHOD, "findUserDeptAndChildren"})
    public List<UUID> findUserDeptAndChildren(UUID userId) {
        if (userId == null) {
            return Collections.emptyList();
        }

        UUID deptId = userMapper.getUserDeptId(userId);
        if (deptId == null) {
            return Collections.emptyList();
        }

        List<UUID> deptIds = deptMapper.selectDeptAndChildren(deptId);
        return deptIds == null ? Collections.emptyList() : deptIds;
    }

    /**
     * 检查用户是否有权访问指定部门。
     *
     * <p>替代 {@code SysUserMapper.hasAccessToDept}。依据用户在 {@code db_permission} 中的数据权限范围
     * （取最小数值码，即最大权限）判断：</p>
     * <ul>
     *   <li>{@link DataScopeConstants#SCOPE_ALL}：允许访问任意部门；</li>
     *   <li>{@link DataScopeConstants#SCOPE_DEPT}：仅允许访问用户所属部门；</li>
     *   <li>{@link DataScopeConstants#SCOPE_DEPT_AND_CHILD}：允许访问用户所属部门及其子部门；</li>
     *   <li>其他范围（自定义 / 仅本人 / 未知）：按「失败即拒绝」原则返回 {@code false}。</li>
     * </ul>
     *
     * @param userId 用户 ID
     * @param deptId 目标部门 ID
     * @return 是否有访问权限
     */
    @Slave
    @Timed(value = TIMED_METRIC, extraTags = {TIMED_TAG_METHOD, "hasAccessToDept"})
    public boolean hasAccessToDept(UUID userId, UUID deptId) {
        if (userId == null || deptId == null) {
            return false;
        }

        Integer dataScope = userRoleMapper.getUserDataScope(userId);
        if (dataScope == null) {
            return false;
        }

        return switch (dataScope) {
            case DataScopeConstants.SCOPE_ALL -> true;
            case DataScopeConstants.SCOPE_DEPT -> Objects.equals(deptId, userMapper.getUserDeptId(userId));
            case DataScopeConstants.SCOPE_DEPT_AND_CHILD -> hasAccessToDeptOrChild(userId, deptId);
            default -> false;
        };
    }

    /**
     * 统计单个部门的用户数。
     *
     * <p>替代 {@code SysUserMapper.countUsersByDeptId}；跨库查询：{@code db_user.sys_user}。</p>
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
     * 批量统计多个部门的用户数。
     *
     * <p>替代 {@code SysUserMapper.countUsersByDeptIds}，单次 SQL 聚合避免 N+1 查询；
     * 跨库查询：{@code db_user.sys_user}。</p>
     *
     * @param deptIds 部门 ID 列表（自动忽略 {@code null} 并去重）
     * @return 部门 ID 到用户数的映射；无有效数据时返回空 Map，未命中部门不计入结果
     */
    @Slave
    @Timed(value = TIMED_METRIC, extraTags = {TIMED_TAG_METHOD, "countUsersByDeptIds"})
    public Map<UUID, Integer> countUsersByDeptIds(List<UUID> deptIds) {
        if (deptIds == null || deptIds.isEmpty()) {
            return Collections.emptyMap();
        }

        List<UUID> distinctDeptIds = QuerySupport.normalizeIds(deptIds);
        if (distinctDeptIds.isEmpty()) {
            return Collections.emptyMap();
        }

        Map<UUID, Map<String, Object>> countResult = userMapper.countUsersByDeptIds(distinctDeptIds);
        if (countResult == null || countResult.isEmpty()) {
            return Collections.emptyMap();
        }

        Map<UUID, Integer> result = new HashMap<>();
        countResult.forEach((deptId, row) -> {
            if (deptId != null) {
                result.put(deptId, row == null ? 0 : QuerySupport.toInt(row.get(USER_COUNT_KEY)));
            }
        });
        return result;
    }

    /** 批量加载负责人姓名，保留首次出现的非空姓名。 */
    private Map<UUID, String> loadLeaderNames(Set<UUID> leaderIds) {
        if (leaderIds.isEmpty()) {
            return Map.of();
        }

        List<SysUser> leaders = userMapper.selectBasicInfoByIds(new ArrayList<>(leaderIds));
        if (leaders == null || leaders.isEmpty()) {
            return Map.of();
        }

        Map<UUID, String> names = new HashMap<>();
        for (SysUser leader : leaders) {
            if (leader != null && leader.getId() != null && leader.getRealName() != null) {
                names.putIfAbsent(leader.getId(), leader.getRealName());
            }
        }
        return names;
    }

    private static DeptDTO toDeptDTO(SysDept dept, Map<UUID, String> leaderNameMap) {
        UUID leaderId = dept.getLeaderId();
        return DeptDTO.builder()
                .id(dept.getId())
                .parentId(dept.getParentId())
                .deptCode(dept.getDeptCode())
                .deptName(dept.getDeptName())
                .deptType(dept.getDeptType())
                .leaderId(leaderId)
                .leaderName(leaderId != null ? leaderNameMap.get(leaderId) : null)
                .phone(dept.getPhone())
                .email(dept.getEmail())
                .isolationLevel(dept.getIsolationLevel())
                .sortOrder(dept.getSortOrder())
                .status(dept.getStatus())
                .build();
    }

    private boolean hasAccessToDeptOrChild(UUID userId, UUID deptId) {
        UUID userDeptId = userMapper.getUserDeptId(userId);
        if (userDeptId == null) {
            return false;
        }
        List<UUID> accessibleDepts = deptMapper.selectDeptAndChildren(userDeptId);
        return accessibleDepts != null && accessibleDepts.contains(deptId);
    }
}
