package com.cognora.platform.system.service.query;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.cognora.platform.common.constant.DataScopeConstants;
import com.cognora.platform.common.data.rw.annotation.Slave;
import com.cognora.platform.common.dto.permission.PermissionDTO;
import com.cognora.platform.common.dto.user.UserDTO;
import com.cognora.platform.common.dto.user.UserDetailDTO;
import com.cognora.platform.common.dto.user.UserInfo;
import com.cognora.platform.common.dto.user.UserQueryRequest;
import com.cognora.platform.common.dto.user.UserSessionDTO;
import com.cognora.platform.common.dto.user.UserSummaryDTO;
import com.cognora.platform.common.exception.BusinessException;
import com.cognora.platform.common.response.ApiResponse;
import com.cognora.platform.common.response.ResultCode;
import com.cognora.platform.common.rest.client.SysAuthServiceClient;
import com.cognora.platform.common.security.PermissionChecker;
import com.cognora.platform.common.tenant.TenantValidationUtil;
import com.cognora.platform.common.web.domain.SecurityUser;
import com.cognora.platform.common.web.util.SecurityUtils;
import com.cognora.platform.system.domain.entity.SysDept;
import com.cognora.platform.system.domain.entity.SysUser;
import com.cognora.platform.system.mapper.SysDeptMapper;
import com.cognora.platform.system.mapper.SysUserMapper;
import com.cognora.platform.system.mapper.SysUserRoleMapper;
import com.cognora.platform.system.service.support.UserReadAccessGuard;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * 用户读侧服务实现，所有方法通过 {@link Slave} 路由至从库。
 *
 * <p>缓存键约定：</p>
 * <ul>
 *   <li>除 {@code userDetails} 外的缓存均使用 {@code tenantAwareCacheKeyGenerator}
 *       实现租户隔离，逻辑键为 {@code <tenantId>:<userId>}；</li>
 *   <li>{@code userDetails} 保持按用户名缓存，因为认证过程发生在租户上下文建立之前，
 *       对应键由 {@code TenantCacheKeys.global(#username)} 生成。</li>
 * </ul>
 *
 * <p>缓存键格式与 {@code UserAuthorizationCacheEvictor} 强绑定，不可随意修改。</p>
 */
@Service
@RequiredArgsConstructor
public class SysUserQueryServiceImpl implements SysUserQueryService {
    private static final String KEY_GEN = "tenantAwareCacheKeyGenerator";
    private static final int MAX_PAGE_SIZE = 100;
    private static final int DEFAULT_PAGE_SIZE = 10;
    private static final int EXPIRING_ROLE_DAYS = 7;

    private static final String STAT_ROLE_COUNT = "roleCount";
    private static final String STAT_TEMPORARY_ROLE_COUNT = "temporaryRoleCount";
    private static final String STAT_EXPIRING_ROLE_COUNT = "expiringRoleCount";
    private static final String STAT_DATA_SCOPE = "dataScope";
    private static final String STAT_MAX_APPROVAL_AMOUNT = "maxApprovalAmount";

    private final SysUserMapper userMapper;
    private final SysDeptMapper deptMapper;
    private final SysUserRoleMapper userRoleMapper;
    private final UserCrossDatabaseQueryService userQueryService;
    private final DeptCrossDatabaseQueryService deptQueryService;
    private final PermissionCrossDatabaseQueryService permissionQueryService;
    private final PermissionChecker permissionChecker;
    private final SysAuthServiceClient authServiceClient;
    private final UserReadAccessGuard userReadAccessGuard;

    /**
     * 分页查询用户列表，并批量补齐部门名称、角色 ID 与角色名称。
     *
     * <p>数据权限范围内的用户 ID 由 {@code db_permission} 提供，因此不能添加
     * {@code @Transactional}：事务提前绑定主库连接后 {@code @DS("permission")} 无法切换，
     * 会报 {@code relation "sys_role" does not exist}。</p>
     */
    @Override
    @Slave
    // 不要加 @Transactional：listUsers 会跨 db_user（用户）与 db_permission（数据权限），
    // 事务提前绑定主库连接后 @DS("permission") 无法切换，会报 relation "sys_role" does not exist。
    public Page<UserSummaryDTO> listUsers(UserQueryRequest request) {
        UserQueryRequest query = request != null ? request : new UserQueryRequest();
        UUID tenantId = TenantValidationUtil.getRequiredTenantId();
        UUID operatorId = SecurityUtils.getCurrentUserUuid().orElse(null);
        String dataScope = permissionChecker.getUserDataScope(operatorId);

        int pageNum = query.getPage() != null && query.getPage() > 0 ? query.getPage() : 1;
        int pageSize = query.getSize() != null && query.getSize() > 0
                ? Math.min(query.getSize(), MAX_PAGE_SIZE) : DEFAULT_PAGE_SIZE;
        Page<SysUser> page = new Page<>(pageNum, pageSize);

        LambdaQueryWrapper<SysUser> wrapper = new LambdaQueryWrapper<>();
        wrapper.like(StringUtils.hasText(query.getUsername()), SysUser::getUsername, query.getUsername())
                .like(StringUtils.hasText(query.getRealName()), SysUser::getRealName, query.getRealName())
                .like(StringUtils.hasText(query.getPhone()), SysUser::getPhone, query.getPhone())
                .like(StringUtils.hasText(query.getEmail()), SysUser::getEmail, query.getEmail())
                .eq(query.getDeptId() != null, SysUser::getDeptId, query.getDeptId())
                .eq(query.getStatus() != null, SysUser::getStatus, query.getStatus())
                .ge(query.getCreateTimeFrom() != null, SysUser::getCreateTime, query.getCreateTimeFrom())
                .le(query.getCreateTimeTo() != null, SysUser::getCreateTime, query.getCreateTimeTo());

        if (query.getRoleId() != null) {
            List<UUID> roleUserIds = userRoleMapper.findUserIdsByRoleId(query.getRoleId());
            if (roleUserIds == null || roleUserIds.isEmpty()) {
                return new Page<>(pageNum, pageSize, 0);
            }
            wrapper.in(SysUser::getId, roleUserIds);
        }

        if (!DataScopeConstants.SCOPE_ALL_NAME.equals(dataScope)) {
            List<UUID> accessibleDeptIds =
                    permissionChecker.getAccessibleDepartmentIds(operatorId, tenantId);
            if (DataScopeConstants.SCOPE_SELF_NAME.equals(dataScope)) {
                wrapper.eq(SysUser::getCreateBy, operatorId);
            } else if (accessibleDeptIds != null && !accessibleDeptIds.isEmpty()) {
                wrapper.in(SysUser::getDeptId, accessibleDeptIds);
            } else {
                return new Page<>(pageNum, pageSize, 0);
            }
        }

        applySort(wrapper, query.getSortBy(), query.getSortOrder());

        Page<SysUser> userPage = userMapper.selectPage(page, wrapper);
        if (userPage == null) {
            return new Page<>(pageNum, pageSize, 0);
        }
        Page<UserSummaryDTO> dtoPage = new Page<>(pageNum, pageSize, userPage.getTotal());
        List<UserSummaryDTO> dtos = userPage.getRecords() == null
                ? Collections.emptyList()
                : userPage.getRecords().stream().map(this::convertToSummary).toList();

        Map<UUID, String> deptNames = loadDeptNames(dtos);
        dtos.forEach(dto -> dto.setDeptName(deptNames.get(dto.getDeptId())));

        Map<UUID, List<Map<String, Object>>> roleRows = userQueryService.findUserRolesWithNamesByUserIds(
                dtos.stream().map(UserSummaryDTO::getId).toList());
        attachSummaryRoles(dtos, roleRows);

        dtoPage.setRecords(new ArrayList<>(dtos));
        return dtoPage;
    }

    /** 按用户名加载认证所需的 {@link SecurityUser}，结果按用户名缓存。 */
    @Override
    @Slave
    @Cacheable(value = "userDetails",
               key = "T(com.cognora.platform.common.tenant.TenantCacheKeys).global(#username)")
    public SecurityUser getUserByUsername(String username) {
        SysUser user = userMapper.findByUsername(username);
        if (user == null) {
            return null;
        }
        return SecurityUser.builder()
                .userId(user.getId())
                .username(user.getUsername())
                .password(user.getPassword())
                .realName(user.getRealName())
                .deptId(user.getDeptId())
                .status(user.getStatus())
                .accountType(user.getAccountType())
                .userLevel(user.getUserLevel())
                .roles(emptySetIfNull(userQueryService.findRoleCodesByUserId(user.getId())))
                .permissions(emptySetIfNull(userQueryService.findPermissionCodesByUserId(user.getId())))
                .twoFactorSecret(user.getTwoFactorSecret())
                .twoFactorEnabled(user.getTwoFactorEnabled())
                .passwordExpireTime(user.getPasswordExpireTime())
                .forceChangePassword(user.getForceChangePassword())
                .build();
    }

    /** 按 ID 查询用户 DTO 并补齐部门名称、角色信息；用户不存在时抛出 {@link BusinessException}。 */
    @Override
    @Slave
    @Cacheable(value = "user", keyGenerator = KEY_GEN)
    public UserDTO getUserById(UUID id) {
        SysUser user = id != null ? userMapper.selectById(id) : null;
        if (user == null) {
            throw new BusinessException(ResultCode.USER_NOT_FOUND.getCode(),
                    ResultCode.USER_NOT_FOUND.getMessage());
        }
        UserDTO dto = convertToDTO(user);
        if (user.getDeptId() != null) {
            SysDept dept = deptMapper.selectByDeptId(user.getDeptId());
            if (dept != null) {
                dto.setDeptName(dept.getDeptName());
            }
        }
        attachUserRoles(dto, userQueryService.findUserRolesWithNames(id));
        return dto;
    }

    /** 查询用户详情，复用 {@link #getUserById(UUID)} 并补充权限编码。 */
    @Override
    @Slave
    public UserDetailDTO getUserDetail(UUID id) {
        // 这里直接复用 getUserById 的聚合结果；自调用不会命中 Spring Cache，
        // 但详情接口前面已经由 UserReadAccessGuard 做过数据范围校验。
        UserDTO dto = getUserById(id);
        UserDetailDTO detail = new UserDetailDTO();
        BeanUtils.copyProperties(dto, detail);
        detail.setPermissions(new ArrayList<>(emptySetIfNull(userQueryService.findPermissionCodesByUserId(id))));
        return detail;
    }

    /** 查询当前用户自身信息（含角色、权限、菜单树）。 */
    @Override
    @Slave
    @Cacheable(value = "userInfo", keyGenerator = KEY_GEN)
    public UserInfo getUserInfo(UUID userId) {
        SysUser user = userId != null ? userMapper.selectById(userId) : null;
        if (user == null) {
            throw new BusinessException(ResultCode.USER_NOT_FOUND.getCode(),
                    ResultCode.USER_NOT_FOUND.getMessage());
        }
        UserInfo info = UserInfo.builder()
                .userId(user.getId())
                .username(user.getUsername())
                .realName(user.getRealName())
                .avatar(user.getAvatar())
                .email(user.getEmail())
                .phone(user.getPhone())
                .deptId(user.getDeptId())
                .userLevel(user.getUserLevel())
                .timezone(user.getTimezone())
                .twoFactorEnabled(user.getTwoFactorEnabled())
                .build();

        info.setRoles(emptySetIfNull(userQueryService.findRoleCodesByUserId(userId)));
        info.setPermissions(emptySetIfNull(userQueryService.findPermissionCodesByUserId(userId)));

        List<PermissionDTO> menuTree = permissionQueryService.findMenuTreeByUserId(userId);
        info.setMenuTree(menuTree != null ? new HashSet<>(menuTree) : new HashSet<>());
        return info;
    }

    /** 查询用户当前持有的临时角色列表。 */
    @Override
    @Slave
    @Cacheable(value = "userTemporaryRoles", keyGenerator = KEY_GEN, unless = "#result == null || #result.isEmpty()")
    public List<Map<String, Object>> getUserTemporaryRoles(UUID userId) {
        List<Map<String, Object>> roles = userQueryService.findTemporaryRolesByUserId(userId);
        return roles != null ? roles : Collections.emptyList();
    }

    @Override
    @Slave
    public boolean canAccessDept(UUID userId, UUID deptId) {
        return deptQueryService.hasAccessToDept(userId, deptId);
    }

    @Override
    @Slave
    @Cacheable(value = "userDataScope", keyGenerator = KEY_GEN)
    public Integer getUserDataScope(UUID userId) {
        return userQueryService.getUserDataScope(userId);
    }

    /**
     * 查询用户的有效会话列表。
     *
     * <p>会话数据由认证服务（platform-auth）持有，这里只做数据范围校验与转发，
     * 不访问本地数据库，因此不加 {@link Slave}；撤销会话是写操作，留在命令侧。</p>
     */
    @Override
    public List<UserSessionDTO> listUserSessions(UUID id) {
        userReadAccessGuard.requireReadable(id);
        ApiResponse<List<UserSessionDTO>> response = authServiceClient.listUserSessions(id);
        if (response == null || response.code() != 200 || response.data() == null) {
            throw new BusinessException(ResultCode.SERVICE_UNAVAILABLE.getCode(),
                    "认证服务不可用，无法查询会话");
        }
        return response.data();
    }

    /** 查询用户角色、临时角色、即将过期角色、数据权限与审批额度等统计信息。 */
    @Override
    @Slave
    public Map<String, Object> getUserStatistics(UUID userId) {
        Map<String, Object> stats = new HashMap<>();
        stats.put(STAT_ROLE_COUNT, userQueryService.countUserRoles(userId));
        stats.put(STAT_TEMPORARY_ROLE_COUNT, userQueryService.countTemporaryRoles(userId));
        stats.put(STAT_EXPIRING_ROLE_COUNT, userQueryService.countExpiringRoles(userId, EXPIRING_ROLE_DAYS));
        stats.put(STAT_DATA_SCOPE, userQueryService.getUserDataScope(userId));
        stats.put(STAT_MAX_APPROVAL_AMOUNT, userQueryService.getMaxApprovalAmount(userId));
        return stats;
    }

    // ==================== 私有辅助方法 ====================

    /** 批量补齐部门名称，避免用户列表出现大量 N+1 跨库查询。 */
    private Map<UUID, String> loadDeptNames(List<UserSummaryDTO> users) {
        List<UUID> deptIds = users.stream()
                .map(UserSummaryDTO::getDeptId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        if (deptIds.isEmpty()) {
            return Collections.emptyMap();
        }
        List<Map<String, Object>> rows = deptMapper.selectDeptNames(deptIds);
        if (rows == null || rows.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<UUID, String> names = new HashMap<>();
        for (Map<String, Object> row : rows) {
            if (row == null) {
                continue;
            }
            UUID deptId = QuerySupport.toUuid(row.get("id"));
            if (deptId != null) {
                Object name = row.get("dept_name");
                names.put(deptId, name != null ? name.toString() : null);
            }
        }
        return names;
    }

    /** 将用户列表的角色行按用户 ID 分组补齐，保证 roleIds 与 roleNames 一一对应。 */
    private static void attachSummaryRoles(List<UserSummaryDTO> users,
                                           Map<UUID, List<Map<String, Object>>> roleRows) {
        if (roleRows == null || roleRows.isEmpty()) {
            return;
        }
        for (UserSummaryDTO dto : users) {
            RoleInfo roleInfo = extractRoleInfo(roleRows.get(dto.getId()), "role_id");
            if (!roleInfo.isEmpty()) {
                dto.setRoleIds(roleInfo.ids());
                dto.setRoleNames(roleInfo.names());
            }
        }
    }

    /** 将单个用户的角色行补齐到 UserDTO，保证 roleIds 与 roleNames 一一对应。 */
    private static void attachUserRoles(UserDTO dto, List<Map<String, Object>> roles) {
        RoleInfo roleInfo = extractRoleInfo(roles, "id");
        if (!roleInfo.isEmpty()) {
            dto.setRoleIds(roleInfo.ids());
            dto.setRoleNames(roleInfo.names());
        }
    }

    /** 从角色行中同步提取 ID 与名称，跳过空行与无效 ID，避免两个列表长度不一致。 */
    private static RoleInfo extractRoleInfo(List<Map<String, Object>> rows, String idKey) {
        if (rows == null || rows.isEmpty()) {
            return new RoleInfo(Collections.emptyList(), Collections.emptyList());
        }
        List<UUID> ids = new ArrayList<>();
        List<String> names = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            if (row == null) {
                continue;
            }
            UUID id = QuerySupport.toUuid(row.get(idKey));
            if (id == null) {
                continue;
            }
            ids.add(id);
            Object name = row.get("name");
            names.add(name != null ? name.toString() : "");
        }
        return new RoleInfo(ids, names);
    }

    private static <T> Set<T> emptySetIfNull(Set<T> values) {
        return values != null ? values : Collections.emptySet();
    }

    private UserDTO convertToDTO(SysUser user) {
        UserDTO dto = new UserDTO();
        BeanUtils.copyProperties(user, dto);
        // 密码哈希绝不能出现在用户列表/详情响应里。
        dto.setPassword(null);
        return dto;
    }

    private UserSummaryDTO convertToSummary(SysUser user) {
        UserSummaryDTO dto = new UserSummaryDTO();
        BeanUtils.copyProperties(user, dto);
        return dto;
    }

    /**
     * 排序字段只接受白名单值；非法值在 DTO 校验阶段已拒绝，这里保留默认排序兜底。
     */
    private void applySort(LambdaQueryWrapper<SysUser> wrapper, String sortBy, String sortOrder) {
        boolean asc = "asc".equalsIgnoreCase(sortOrder);
        String field = StringUtils.hasText(sortBy) ? sortBy : "createTime";
        switch (field) {
            case "username" -> wrapper.orderBy(true, asc, SysUser::getUsername);
            case "realName" -> wrapper.orderBy(true, asc, SysUser::getRealName);
            case "status" -> wrapper.orderBy(true, asc, SysUser::getStatus);
            case "lastLoginTime" -> wrapper.orderBy(true, asc, SysUser::getLastLoginTime);
            case "createTime" -> wrapper.orderBy(true, asc, SysUser::getCreateTime);
            default -> wrapper.orderByDesc(SysUser::getCreateTime);
        }
    }

    private record RoleInfo(List<UUID> ids, List<String> names) {
        boolean isEmpty() {
            return ids.isEmpty();
        }
    }
}
