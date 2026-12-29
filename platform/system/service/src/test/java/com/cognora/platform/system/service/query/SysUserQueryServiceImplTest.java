package com.cognora.platform.system.service.query;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.cognora.platform.common.constant.DataScopeConstants;
import com.cognora.platform.common.dto.user.UserDTO;
import com.cognora.platform.common.dto.user.UserDetailDTO;
import com.cognora.platform.common.dto.user.UserInfo;
import com.cognora.platform.common.dto.user.UserQueryRequest;
import com.cognora.platform.common.dto.user.UserSessionDTO;
import com.cognora.platform.common.dto.user.UserSummaryDTO;
import com.cognora.platform.common.exception.BusinessException;
import com.cognora.platform.common.response.ApiResponse;
import com.cognora.platform.common.rest.client.SysAuthServiceClient;
import com.cognora.platform.common.tenant.TenantContextHolder;
import com.cognora.platform.common.web.domain.SecurityUser;
import com.cognora.platform.common.web.util.SecurityUtils;
import com.cognora.platform.system.domain.entity.SysDept;
import com.cognora.platform.system.domain.entity.SysUser;
import com.cognora.platform.system.mapper.SysDeptMapper;
import com.cognora.platform.system.mapper.SysUserMapper;
import com.cognora.platform.system.mapper.SysUserRoleMapper;
import com.cognora.platform.system.service.support.UserReadAccessGuard;
import com.cognora.platform.common.security.PermissionChecker;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.cache.annotation.Cacheable;

import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * SysUserQueryServiceImpl 单元测试。
 */
@ExtendWith(MockitoExtension.class)
class SysUserQueryServiceImplTest {

    @Mock
    private SysUserMapper userMapper;
    @Mock
    private SysDeptMapper deptMapper;
    @Mock
    private SysUserRoleMapper userRoleMapper;
    @Mock
    private UserCrossDatabaseQueryService userQueryService;
    @Mock
    private DeptCrossDatabaseQueryService deptQueryService;
    @Mock
    private PermissionCrossDatabaseQueryService permissionQueryService;
    @Mock
    private PermissionChecker permissionChecker;
    @Mock
    private SysAuthServiceClient authServiceClient;
    @Mock
    private UserReadAccessGuard userReadAccessGuard;

    @InjectMocks
    private SysUserQueryServiceImpl service;

    private UUID tenantId;
    private UUID operatorId;
    private UUID userId;
    private UUID deptId;
    private SysUser user;

    @BeforeEach
    void setUp() {
        tenantId = UUID.randomUUID();
        operatorId = UUID.randomUUID();
        userId = UUID.randomUUID();
        deptId = UUID.randomUUID();

        TenantContextHolder.setTenantId(tenantId);
        SecurityUtils.setProvider(new SecurityUtils.CurrentUserProvider() {
            @Override public Optional<String> getCurrentUsername() { return Optional.of("operator"); }
            @Override public Optional<String> getCurrentUserId() { return Optional.of(operatorId.toString()); }
            @Override public boolean isAuthenticated() { return true; }
            @Override public Collection<String> getAuthorities() { return Collections.emptyList(); }
        });

        user = new SysUser();
        user.setId(userId);
        user.setUsername("alice");
        user.setRealName("Alice");
        user.setPassword("secret-hash");
        user.setDeptId(deptId);
        user.setStatus(1);
    }

    @AfterEach
    void tearDown() {
        TenantContextHolder.clear();
        SecurityUtils.setProvider(null);
    }

    @Test
    void listUsers_AllScope_AggregatesDeptNamesAndAlignsRoles() {
        UserQueryRequest request = new UserQueryRequest();
        request.setPage(1);
        request.setSize(20);
        Page<SysUser> userPage = new Page<>(1, 20, 1);
        userPage.setRecords(List.of(user));

        UUID roleId = UUID.randomUUID();
        Map<String, Object> roleRow = new HashMap<>();
        roleRow.put("role_id", roleId.toString());
        roleRow.put("name", "Admin");

        when(permissionChecker.getUserDataScope(operatorId)).thenReturn(DataScopeConstants.SCOPE_ALL_NAME);
        when(userMapper.selectPage(any(), any())).thenReturn(userPage);
        when(deptMapper.selectDeptNames(List.of(deptId)))
                .thenReturn(List.of(Map.of("id", deptId.toString(), "dept_name", "研发部")));
        when(userQueryService.findUserRolesWithNamesByUserIds(List.of(userId)))
                .thenReturn(Map.of(userId, List.of(roleRow)));

        Page<UserSummaryDTO> result = service.listUsers(request);

        assertEquals(1, result.getTotal());
        assertEquals(1, result.getRecords().size());
        UserSummaryDTO dto = result.getRecords().get(0);
        assertEquals("研发部", dto.getDeptName());
        assertEquals(List.of(roleId), dto.getRoleIds());
        assertEquals(List.of("Admin"), dto.getRoleNames());
    }

    @Test
    void listUsers_RoleRowsWithInvalidIdAndNullName_AreSkippedOrNormalized() {
        UserQueryRequest request = new UserQueryRequest();
        Page<SysUser> userPage = new Page<>(1, 10, 1);
        userPage.setRecords(List.of(user));
        UUID roleId = UUID.randomUUID();
        Map<String, Object> validRow = new HashMap<>();
        validRow.put("role_id", roleId);
        validRow.put("name", null);
        Map<String, Object> invalidRow = new HashMap<>();
        invalidRow.put("role_id", "not-a-uuid");
        invalidRow.put("name", "Ignored");

        when(permissionChecker.getUserDataScope(operatorId)).thenReturn(DataScopeConstants.SCOPE_ALL_NAME);
        when(userMapper.selectPage(any(), any())).thenReturn(userPage);
        when(deptMapper.selectDeptNames(anyList())).thenReturn(null);
        when(userQueryService.findUserRolesWithNamesByUserIds(List.of(userId)))
                .thenReturn(Map.of(userId, Arrays.asList(validRow, invalidRow, null)));

        Page<UserSummaryDTO> result = service.listUsers(request);

        UserSummaryDTO dto = result.getRecords().get(0);
        assertNull(dto.getDeptName());
        assertEquals(List.of(roleId), dto.getRoleIds());
        assertEquals(List.of(""), dto.getRoleNames());
    }

    @Test
    void listUsers_NullRequest_UsesDefaultPagination() {
        Page<SysUser> userPage = new Page<>(1, 10, 0);
        userPage.setRecords(Collections.emptyList());

        when(permissionChecker.getUserDataScope(operatorId)).thenReturn(DataScopeConstants.SCOPE_ALL_NAME);
        when(userMapper.selectPage(any(), any())).thenReturn(userPage);
        when(userQueryService.findUserRolesWithNamesByUserIds(Collections.emptyList()))
                .thenReturn(Collections.emptyMap());

        Page<UserSummaryDTO> result = service.listUsers(null);

        assertEquals(1, result.getCurrent());
        assertEquals(10, result.getSize());
        assertTrue(result.getRecords().isEmpty());
    }

    @Test
    void listUsers_NonAllScopeWithNullAccessibleDepts_ReturnsEmptyPage() {
        UserQueryRequest request = new UserQueryRequest();
        when(permissionChecker.getUserDataScope(operatorId)).thenReturn(DataScopeConstants.SCOPE_DEPT_NAME);
        when(permissionChecker.getAccessibleDepartmentIds(operatorId, tenantId)).thenReturn(null);

        Page<UserSummaryDTO> result = service.listUsers(request);

        assertEquals(0, result.getTotal());
        assertTrue(result.getRecords().isEmpty());
        verify(userMapper, never()).selectPage(any(), any());
    }

    @Test
    void listUsers_RoleIdWithNoUsers_ReturnsEmptyPage() {
        UserQueryRequest request = new UserQueryRequest();
        UUID roleId = UUID.randomUUID();
        request.setRoleId(roleId);

        when(permissionChecker.getUserDataScope(operatorId)).thenReturn(DataScopeConstants.SCOPE_ALL_NAME);
        when(userRoleMapper.findUserIdsByRoleId(roleId)).thenReturn(Collections.emptyList());

        Page<UserSummaryDTO> result = service.listUsers(request);

        assertEquals(0, result.getTotal());
        verify(userMapper, never()).selectPage(any(), any());
    }

    @Test
    void getUserById_WithStringRoleId_ConvertsRolesAndStripsPassword() {
        UUID roleId = UUID.randomUUID();
        SysDept dept = new SysDept();
        dept.setDeptName("产品部");

        when(userMapper.selectById(userId)).thenReturn(user);
        when(deptMapper.selectByDeptId(deptId)).thenReturn(dept);
        when(userQueryService.findUserRolesWithNames(userId)).thenReturn(List.of(
                Map.of("id", roleId.toString(), "name", "Admin"),
                Map.of("id", "bad-uuid", "name", "Ignored")));

        UserDTO dto = service.getUserById(userId);

        assertNull(dto.getPassword());
        assertEquals("产品部", dto.getDeptName());
        assertEquals(List.of(roleId), dto.getRoleIds());
        assertEquals(List.of("Admin"), dto.getRoleNames());
    }

    @Test
    void getUserById_NullId_ThrowsUserNotFound() {
        assertThrows(BusinessException.class, () -> service.getUserById(null));
        verify(userMapper, never()).selectById(any());
    }

    @Test
    void getUserDetail_NullPermissionSet_ReturnsEmptyPermissions() {
        UserDTO dto = new UserDTO();
        dto.setId(userId);
        dto.setUsername("alice");
        when(userMapper.selectById(userId)).thenReturn(user);
        when(userQueryService.findUserRolesWithNames(userId)).thenReturn(Collections.emptyList());
        when(userQueryService.findPermissionCodesByUserId(userId)).thenReturn(null);

        UserDetailDTO detail = service.getUserDetail(userId);

        assertEquals("alice", detail.getUsername());
        assertTrue(detail.getPermissions().isEmpty());
    }

    @Test
    void getUserInfo_NullMenuTree_ReturnsEmptyMenuSet() {
        when(userMapper.selectById(userId)).thenReturn(user);
        when(userQueryService.findRoleCodesByUserId(userId)).thenReturn(Set.of("ADMIN"));
        when(userQueryService.findPermissionCodesByUserId(userId)).thenReturn(Set.of("user:list"));
        when(permissionQueryService.findMenuTreeByUserId(userId)).thenReturn(null);

        UserInfo info = service.getUserInfo(userId);

        assertEquals(userId, info.getUserId());
        assertEquals(Set.of("ADMIN"), info.getRoles());
        assertEquals(Set.of("user:list"), info.getPermissions());
        assertTrue(info.getMenuTree().isEmpty());
    }

    @Test
    void getUserInfo_UserNotFound_ThrowsBusinessException() {
        when(userMapper.selectById(userId)).thenReturn(null);

        assertThrows(BusinessException.class, () -> service.getUserInfo(userId));
    }

    @Test
    void getUserByUsername_NullRolesAndPermissions_ReturnsEmptySets() {
        when(userMapper.findByUsername("alice")).thenReturn(user);
        when(userQueryService.findRoleCodesByUserId(userId)).thenReturn(null);
        when(userQueryService.findPermissionCodesByUserId(userId)).thenReturn(null);

        SecurityUser securityUser = service.getUserByUsername("alice");

        assertEquals(userId, securityUser.getUserId());
        assertTrue(securityUser.getRoles().isEmpty());
        assertTrue(securityUser.getPermissions().isEmpty());
    }

    @Test
    void getUserTemporaryRoles_MapperReturnsNull_ReturnsEmptyList() {
        when(userQueryService.findTemporaryRolesByUserId(userId)).thenReturn(null);

        assertTrue(service.getUserTemporaryRoles(userId).isEmpty());
    }

    @Test
    void getUserStatistics_DelegatesWithSevenDaysWindow() {
        when(userQueryService.countUserRoles(userId)).thenReturn(2);
        when(userQueryService.countTemporaryRoles(userId)).thenReturn(1);
        when(userQueryService.countExpiringRoles(userId, 7)).thenReturn(3);
        when(userQueryService.getUserDataScope(userId)).thenReturn(3);
        when(userQueryService.getMaxApprovalAmount(userId)).thenReturn(BigDecimal.TEN);

        Map<String, Object> stats = service.getUserStatistics(userId);

        assertEquals(2, stats.get("roleCount"));
        assertEquals(1, stats.get("temporaryRoleCount"));
        assertEquals(3, stats.get("expiringRoleCount"));
        assertEquals(3, stats.get("dataScope"));
        assertEquals(BigDecimal.TEN, stats.get("maxApprovalAmount"));
    }

    @Test
    void listUserSessions_ChecksAccessThenDelegatesToAuthService() {
        UserSessionDTO session = new UserSessionDTO();
        when(authServiceClient.listUserSessions(userId))
                .thenReturn(ApiResponse.success(List.of(session)));

        List<UserSessionDTO> sessions = service.listUserSessions(userId);

        assertEquals(1, sessions.size());
        verify(userReadAccessGuard).requireReadable(userId);
        verify(authServiceClient).listUserSessions(userId);
    }

    @Test
    void listUserSessions_AuthServiceUnavailable_ThrowsBusinessException() {
        when(authServiceClient.listUserSessions(userId)).thenReturn(null);

        assertThrows(BusinessException.class, () -> service.listUserSessions(userId));
        verify(userReadAccessGuard).requireReadable(userId);
    }

    @Test
    void listUsers_NullUserPage_ReturnsEmptyPage() {
        when(permissionChecker.getUserDataScope(operatorId)).thenReturn(DataScopeConstants.SCOPE_ALL_NAME);
        when(userMapper.selectPage(any(), any())).thenReturn(null);

        Page<UserSummaryDTO> result = service.listUsers(new UserQueryRequest());

        assertEquals(0, result.getTotal());
        assertTrue(result.getRecords().isEmpty());
        verify(userQueryService, never()).findUserRolesWithNamesByUserIds(anyList());
    }

    @Test
    void cacheAnnotationsRemainTenantAware() throws Exception {
        assertCacheable("user", "tenantAwareCacheKeyGenerator", null);
        assertCacheable("userInfo", "tenantAwareCacheKeyGenerator", null);
        assertCacheable("userTemporaryRoles", "tenantAwareCacheKeyGenerator",
                "#result == null || #result.isEmpty()");
        assertCacheable("userDataScope", "tenantAwareCacheKeyGenerator", null);
        assertCacheable("userDetails", null, null);
    }

    private static void assertCacheable(String cacheName, String keyGenerator, String unless) throws Exception {
        Method method = Arrays.stream(SysUserQueryServiceImpl.class.getDeclaredMethods())
                .filter(m -> m.isAnnotationPresent(Cacheable.class))
                .filter(m -> cacheName.equals(m.getAnnotation(Cacheable.class).value()[0]))
                .findFirst()
                .orElseThrow();
        Cacheable cacheable = method.getAnnotation(Cacheable.class);
        assertEquals(cacheName, cacheable.value()[0]);
        assertEquals(keyGenerator, cacheable.keyGenerator().isEmpty() ? null : cacheable.keyGenerator());
        assertEquals(unless == null ? "" : unless, cacheable.unless());
    }
}
