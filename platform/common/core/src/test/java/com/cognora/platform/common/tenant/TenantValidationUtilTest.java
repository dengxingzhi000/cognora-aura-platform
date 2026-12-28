package com.cognora.platform.common.tenant;

import com.cognora.platform.common.constant.RoleConstants;
import com.cognora.platform.common.exception.BusinessException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * TenantValidationUtil 单元测试。
 */
class TenantValidationUtilTest {

    @AfterEach
    void tearDown() {
        TenantContextHolder.clear();
    }

    @Test
    void getRequiredTenantIdReturnsContextOrThrows() {
        UUID tenantId = UUID.randomUUID();
        TenantContextHolder.setTenantId(tenantId);
        assertEquals(tenantId, TenantValidationUtil.getRequiredTenantId());

        TenantContextHolder.clear();
        assertThrows(BusinessException.class, TenantValidationUtil::getRequiredTenantId);
    }

    @Test
    void validateDataOwnershipChecksNullAndMismatch() {
        UUID tenantId = UUID.randomUUID();
        TenantContextHolder.setTenantId(tenantId);

        assertDoesNotThrow(() -> TenantValidationUtil.validateDataOwnership(tenantId));
        assertThrows(BusinessException.class, () -> TenantValidationUtil.validateDataOwnership(null));
        assertThrows(BusinessException.class,
                () -> TenantValidationUtil.validateDataOwnership(UUID.randomUUID()));
    }

    @Test
    void userTypeBasedHelpers() {
        assertTrue(TenantValidationUtil.isPlatformAdmin(RoleConstants.USER_TYPE_PLATFORM_ADMIN));
        assertFalse(TenantValidationUtil.isPlatformAdmin(RoleConstants.USER_TYPE_TENANT_ADMIN));
        assertTrue(TenantValidationUtil.isTenantAdmin(RoleConstants.USER_TYPE_TENANT_ADMIN));
        assertFalse(TenantValidationUtil.isTenantAdmin(RoleConstants.USER_TYPE_TENANT_USER));
        assertTrue(TenantValidationUtil.hasAdminPrivilege(RoleConstants.USER_TYPE_PLATFORM_ADMIN));
        assertTrue(TenantValidationUtil.hasAdminPrivilege(RoleConstants.USER_TYPE_TENANT_ADMIN));
        assertFalse(TenantValidationUtil.hasAdminPrivilege(RoleConstants.USER_TYPE_TENANT_USER));
    }

    @Test
    void platformAdminDependsOnTenantContext() {
        UUID tenantId = UUID.randomUUID();
        TenantContextHolder.setTenantId(tenantId);
        assertFalse(TenantValidationUtil.isPlatformAdmin());
        assertTrue(TenantValidationUtil.isTenantUser());

        TenantContextHolder.clear();
        // common-core 测试类路径不含 SecurityUtils，走 ClassNotFoundException 兜底：无租户即平台管理员
        assertTrue(TenantValidationUtil.isPlatformAdmin());
        assertFalse(TenantValidationUtil.isTenantUser());
    }

    @Test
    void validateRoleAndPermissionAccess() {
        UUID tenantId = UUID.randomUUID();
        TenantContextHolder.setTenantId(tenantId);

        assertDoesNotThrow(() -> TenantValidationUtil.validateRoleAccess(null));
        assertDoesNotThrow(() -> TenantValidationUtil.validateRoleAccess(tenantId));
        assertThrows(BusinessException.class, () -> TenantValidationUtil.validateRoleAccess(UUID.randomUUID()));

        assertDoesNotThrow(() -> TenantValidationUtil.validatePermissionAccess(null));
        assertDoesNotThrow(() -> TenantValidationUtil.validatePermissionAccess(tenantId));
        assertThrows(BusinessException.class,
                () -> TenantValidationUtil.validatePermissionAccess(UUID.randomUUID()));
    }

    @Test
    void validateRoleAccessRequiresTenantForTenantRole() {
        assertThrows(BusinessException.class, () -> TenantValidationUtil.validateRoleAccess(UUID.randomUUID()));
    }

    @Test
    void platformResourceCreationAndRequirePlatformAdmin() {
        assertDoesNotThrow(() -> TenantValidationUtil.validatePlatformResourceCreation(
                RoleConstants.USER_TYPE_PLATFORM_ADMIN));
        assertThrows(BusinessException.class, () -> TenantValidationUtil.validatePlatformResourceCreation(
                RoleConstants.USER_TYPE_TENANT_USER));

        TenantContextHolder.setTenantId(UUID.randomUUID());
        assertThrows(BusinessException.class, TenantValidationUtil::requirePlatformAdmin);

        TenantContextHolder.clear();
        assertDoesNotThrow(TenantValidationUtil::requirePlatformAdmin);
    }

    @Test
    void allowCrossTenantAccessOnlyForPlatformAdmin() {
        UUID currentTenant = UUID.randomUUID();
        UUID targetTenant = UUID.randomUUID();

        assertFalse(TenantValidationUtil.allowCrossTenantAccess(RoleConstants.USER_TYPE_TENANT_USER, targetTenant));

        TenantContextHolder.clear();
        assertTrue(TenantValidationUtil.allowCrossTenantAccess(
                RoleConstants.USER_TYPE_PLATFORM_ADMIN, targetTenant));

        TenantContextHolder.setTenantId(currentTenant);
        assertTrue(TenantValidationUtil.allowCrossTenantAccess(
                RoleConstants.USER_TYPE_PLATFORM_ADMIN, targetTenant));
        assertFalse(TenantValidationUtil.allowCrossTenantAccess(
                RoleConstants.USER_TYPE_PLATFORM_ADMIN, currentTenant));
    }

    @Test
    void validateDepartmentOwnershipAndLogging() {
        UUID tenantId = UUID.randomUUID();
        TenantContextHolder.setTenantId(tenantId);

        assertDoesNotThrow(() -> TenantValidationUtil.validateDepartmentOwnership(tenantId));
        assertThrows(BusinessException.class, () -> TenantValidationUtil.validateDepartmentOwnership(null));
        assertThrows(BusinessException.class,
                () -> TenantValidationUtil.validateDepartmentOwnership(UUID.randomUUID()));

        assertDoesNotThrow(() -> TenantValidationUtil.logTenantOperation("CREATE", "DEPT", UUID.randomUUID()));
    }
}
