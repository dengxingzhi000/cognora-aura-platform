package com.cognora.platform.common.security;

import com.cognora.platform.common.constant.DataScopeConstants;
import com.cognora.platform.common.entity.SysDataPermissionRule;
import com.cognora.platform.common.exception.BusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * PermissionChecker 分支覆盖测试：角色、权限集合、数据范围与角色分配校验。
 */
class PermissionCheckerBranchesTest {

    private PermissionQueryService query;
    private PermissionChecker checker;

    @BeforeEach
    void setUp() {
        query = mock(PermissionQueryService.class);
        checker = new PermissionChecker(query, new ObjectMapper());
    }

    @Test
    void roleChecks() {
        UUID userId = UUID.randomUUID();
        when(query.getUserRoles(userId)).thenReturn(Set.of("ROLE_ADMIN"));

        assertTrue(checker.hasRole(userId, "ROLE_ADMIN"));
        assertFalse(checker.hasRole(userId, "ROLE_USER"));
        assertFalse(checker.hasRole(null, "ROLE_ADMIN"));
        assertFalse(checker.hasRole(userId, null));
        assertFalse(checker.hasRole(userId, " "));

        assertDoesNotThrow(() -> checker.requireRole(userId, "ROLE_ADMIN"));
        assertThrows(BusinessException.class, () -> checker.requireRole(userId, "ROLE_USER"));
    }

    @Test
    void permissionSetChecks() {
        UUID userId = UUID.randomUUID();
        when(query.getUserPermissions(userId)).thenReturn(Set.of("user:list", "user:edit"));

        assertTrue(checker.hasAnyPermission(userId, List.of("user:delete", "user:list")));
        assertFalse(checker.hasAnyPermission(userId, List.of("user:delete")));
        assertFalse(checker.hasAnyPermission(null, List.of("user:list")));
        assertFalse(checker.hasAnyPermission(userId, null));
        assertFalse(checker.hasAnyPermission(userId, List.of()));

        assertTrue(checker.hasAllPermissions(userId, List.of("user:list", "user:edit")));
        assertFalse(checker.hasAllPermissions(userId, List.of("user:list", "user:delete")));
        assertFalse(checker.hasAllPermissions(null, List.of("user:list")));
        assertFalse(checker.hasAllPermissions(userId, null));
        assertFalse(checker.hasAllPermissions(userId, List.of()));

        assertTrue(checker.hasButtonPermission(userId, "user:list"));
        assertDoesNotThrow(() -> checker.requirePermission(userId, "user:list"));
        assertThrows(BusinessException.class, () -> checker.requirePermission(userId, "user:delete"));
    }

    @Test
    void departmentDataAccessBranches() {
        UUID userId = UUID.randomUUID();
        UUID userDept = UUID.randomUUID();
        UUID targetDept = UUID.randomUUID();

        assertTrue(checker.canAccessDepartmentData(userId, userDept, targetDept,
                DataScopeConstants.SCOPE_ALL_NAME, "/1", "/2"));
        assertFalse(checker.canAccessDepartmentData(userId, userDept, targetDept,
                DataScopeConstants.SCOPE_SELF_NAME, "/1", "/2"));
        assertTrue(checker.canAccessDepartmentData(userId, userDept, userDept,
                DataScopeConstants.SCOPE_DEPT_NAME, "/1", "/1"));
        assertFalse(checker.canAccessDepartmentData(userId, null, userDept,
                DataScopeConstants.SCOPE_DEPT_NAME, null, "/1"));
        assertTrue(checker.canAccessDepartmentData(userId, userDept, targetDept,
                DataScopeConstants.SCOPE_DEPT_AND_SUB_NAME, "/1/", "/1/2/"));
        assertFalse(checker.canAccessDepartmentData(userId, userDept, targetDept,
                DataScopeConstants.SCOPE_DEPT_AND_SUB_NAME, "/1/", "/2/"));
        assertFalse(checker.canAccessDepartmentData(userId, null, targetDept,
                DataScopeConstants.SCOPE_DEPT_AND_SUB_NAME, null, "/2/"));
        assertFalse(checker.canAccessDepartmentData(userId, userDept, targetDept,
                DataScopeConstants.SCOPE_DEPT_AND_SUB_NAME, "/1/", null));
        assertFalse(checker.canAccessDepartmentData(userId, userDept, targetDept, "UNKNOWN", "/1", "/2"));
    }

    @Test
    void customDataPermissionRules() {
        UUID userId = UUID.randomUUID();
        UUID allowedDept = UUID.randomUUID();
        UUID otherDept = UUID.randomUUID();

        SysDataPermissionRule disabled = new SysDataPermissionRule();
        disabled.setEnabled(false);
        disabled.setRuleType("INCLUDE");
        disabled.setRuleValue("[\"" + allowedDept + "\"]");

        SysDataPermissionRule invalidJson = new SysDataPermissionRule();
        invalidJson.setEnabled(true);
        invalidJson.setRuleType("INCLUDE");
        invalidJson.setRuleValue("not-json");

        SysDataPermissionRule include = new SysDataPermissionRule();
        include.setEnabled(true);
        include.setRuleType("INCLUDE");
        include.setRuleValue("[\"" + allowedDept + "\"]");

        SysDataPermissionRule exclude = new SysDataPermissionRule();
        exclude.setEnabled(true);
        exclude.setRuleType("EXCLUDE");
        exclude.setRuleValue("[\"" + allowedDept + "\"]");

        when(query.getCustomDataPermissionRules(userId, null))
                .thenReturn(null, List.of(disabled, invalidJson, include), List.of(exclude), List.of(include));

        assertFalse(checker.canAccessDepartmentData(userId, null, allowedDept,
                DataScopeConstants.SCOPE_CUSTOM_NAME, null, null));
        assertTrue(checker.canAccessDepartmentData(userId, null, allowedDept,
                DataScopeConstants.SCOPE_CUSTOM_NAME, null, null));
        assertTrue(checker.canAccessDepartmentData(userId, null, otherDept,
                DataScopeConstants.SCOPE_CUSTOM_NAME, null, null));
        assertFalse(checker.canAccessDepartmentData(userId, null, otherDept,
                DataScopeConstants.SCOPE_CUSTOM_NAME, null, null));
        // targetDeptId 为 null 时 INCLUDE 规则不命中
        assertFalse(checker.canAccessDepartmentData(userId, null, null,
                DataScopeConstants.SCOPE_CUSTOM_NAME, null, null));
    }

    @Test
    void cannotOperateResourceBranches() {
        UUID userId = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();
        UUID userDept = UUID.randomUUID();
        UUID resourceDept = UUID.randomUUID();

        assertFalse(checker.cannotOperateResource(userId, ownerId, resourceDept,
                DataScopeConstants.SCOPE_ALL_NAME));
        assertFalse(checker.cannotOperateResource(userId, userId, resourceDept,
                DataScopeConstants.SCOPE_SELF_NAME));
        assertTrue(checker.cannotOperateResource(userId, ownerId, resourceDept,
                DataScopeConstants.SCOPE_SELF_NAME));

        when(query.getUserDeptId(userId)).thenReturn(userDept);
        when(query.getDeptPath(userDept)).thenReturn("/1/2/");
        when(query.getDeptPath(resourceDept)).thenReturn("/1/2/3/");
        assertFalse(checker.cannotOperateResource(userId, ownerId, resourceDept,
                DataScopeConstants.SCOPE_DEPT_AND_SUB_NAME));

        when(query.getUserDeptId(userId)).thenReturn(null);
        assertTrue(checker.cannotOperateResource(userId, ownerId, null,
                DataScopeConstants.SCOPE_DEPT_NAME));
        assertTrue(checker.cannotOperateResource(userId, ownerId, resourceDept, "UNKNOWN"));
    }

    @Test
    void roleAssignmentAndDelegatedQueries() {
        UUID userId = UUID.randomUUID();
        UUID tenantId = UUID.randomUUID();
        UUID operator = UUID.randomUUID();

        when(query.getUserDataScope(userId)).thenReturn(DataScopeConstants.SCOPE_DEPT_NAME);
        when(query.getAccessibleDepartmentIds(userId, tenantId, DataScopeConstants.SCOPE_DEPT_NAME))
                .thenReturn(List.of(UUID.randomUUID()));

        assertEquals(DataScopeConstants.SCOPE_DEPT_NAME, checker.getUserDataScope(userId));
        assertEquals(1, checker.getAccessibleDepartmentIds(userId, tenantId).size());

        assertTrue(checker.canAssignRole(operator, 1, 1));
        assertTrue(checker.canAssignRole(operator, 2, 1));
        assertTrue(checker.canAssignRole(operator, 3, 1));
        assertFalse(checker.canAssignRole(operator, 1, 2));
        assertFalse(checker.canAssignRole(operator, null, 1));
        assertFalse(checker.canAssignRole(operator, 1, null));
        assertDoesNotThrow(() -> checker.requireRoleAssignmentPermission(operator, 3, 1));
        assertThrows(BusinessException.class, () -> checker.requireRoleAssignmentPermission(operator, 1, 3));
    }
}
