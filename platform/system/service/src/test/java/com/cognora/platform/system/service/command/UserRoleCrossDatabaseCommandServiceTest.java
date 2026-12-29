package com.cognora.platform.system.service.command;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.cognora.platform.common.data.rw.annotation.Master;
import com.cognora.platform.common.exception.BusinessException;
import com.cognora.platform.common.response.ResultCode;
import com.cognora.platform.common.tenant.TenantContextHolder;
import com.cognora.platform.system.mapper.SysUserRoleMapper;
import io.micrometer.core.annotation.Timed;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.LoggerFactory;

import java.lang.reflect.Method;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * UserRoleCrossDatabaseCommandService 单元测试。
 *
 * <p>覆盖三类行为：参数校验（缺参时不做写入）、租户校验（缺少租户上下文时快速失败）、
 * 以及写入前的角色 ID 归一化（剔除 {@code null} 与重复项）。</p>
 *
 * @author Deng
 * @since 2025-01-16
 */
@ExtendWith(MockitoExtension.class)
class UserRoleCrossDatabaseCommandServiceTest {

    @Mock
    private SysUserRoleMapper userRoleMapper;

    @InjectMocks
    private UserRoleCrossDatabaseCommandService service;

    private Logger logger;
    private ListAppender<ILoggingEvent> appender;

    private UUID testUserId;
    private UUID testRoleId;
    private UUID testCreateBy;
    private UUID testTenantId;
    private List<UUID> testRoleIds;
    private LocalDateTime testEffectiveTime;
    private LocalDateTime testExpireTime;

    @BeforeEach
    void setUp() {
        testUserId = UUID.randomUUID();
        testRoleId = UUID.randomUUID();
        testCreateBy = UUID.randomUUID();
        testTenantId = UUID.randomUUID();
        testRoleIds = Arrays.asList(testRoleId, UUID.randomUUID(), UUID.randomUUID());
        testEffectiveTime = LocalDateTime.now();
        testExpireTime = LocalDateTime.now().plusDays(30);
        TenantContextHolder.setTenantId(testTenantId);

        logger = (Logger) LoggerFactory.getLogger(UserRoleCrossDatabaseCommandService.class);
        appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);
        logger.setLevel(Level.DEBUG);
    }

    @AfterEach
    void tearDown() {
        logger.detachAppender(appender);
        appender.stop();
        TenantContextHolder.clear();
    }

    // ========================================
    // 用户角色关联写入操作测试
    // ========================================

    @Test
    void batchInsertUserRoles_WithValidParameters_ReturnsInsertedCount() {
        // Arrange
        when(userRoleMapper.batchInsert(testUserId, testRoleIds, testCreateBy, testTenantId)).thenReturn(3);

        // Act
        int result = service.batchInsertUserRoles(testUserId, testRoleIds, testCreateBy);

        // Assert
        assertEquals(3, result);
        verify(userRoleMapper).batchInsert(testUserId, testRoleIds, testCreateBy, testTenantId);
    }

    @Test
    void batchInsertUserRoles_WithNullUserId_ReturnsZero() {
        // Act
        int result = service.batchInsertUserRoles(null, testRoleIds, testCreateBy);

        // Assert
        assertEquals(0, result);
        verify(userRoleMapper, never()).batchInsert(any(), anyList(), any(), any());
    }

    @Test
    void batchInsertUserRoles_WithNullRoleIds_ReturnsZero() {
        // Act
        int result = service.batchInsertUserRoles(testUserId, null, testCreateBy);

        // Assert
        assertEquals(0, result);
        verify(userRoleMapper, never()).batchInsert(any(), anyList(), any(), any());
    }

    @Test
    void batchInsertUserRoles_WithEmptyRoleIds_ReturnsZero() {
        // Act
        int result = service.batchInsertUserRoles(testUserId, Collections.emptyList(), testCreateBy);

        // Assert
        assertEquals(0, result);
        verify(userRoleMapper, never()).batchInsert(any(), anyList(), any(), any());
    }

    @Test
    void batchInsertUserRoles_WithSingleRole_ReturnsOne() {
        // Arrange
        List<UUID> singleRole = Collections.singletonList(testRoleId);
        when(userRoleMapper.batchInsert(testUserId, singleRole, testCreateBy, testTenantId)).thenReturn(1);

        // Act
        int result = service.batchInsertUserRoles(testUserId, singleRole, testCreateBy);

        // Assert
        assertEquals(1, result);
        verify(userRoleMapper).batchInsert(testUserId, singleRole, testCreateBy, testTenantId);
    }

    @Test
    void batchInsertUserRoles_MapperReturnsZero_ReturnsZero() {
        // Arrange
        when(userRoleMapper.batchInsert(testUserId, testRoleIds, testCreateBy, testTenantId)).thenReturn(0);

        // Act
        int result = service.batchInsertUserRoles(testUserId, testRoleIds, testCreateBy);

        // Assert
        assertEquals(0, result);
        verify(userRoleMapper).batchInsert(testUserId, testRoleIds, testCreateBy, testTenantId);
    }

    @Test
    void batchInsertUserRoles_WithNullRoleIdInList_FiltersNullBeforeInsert() {
        // Arrange：混入 null 的角色列表不应写入 role_id IS NULL 的脏数据
        List<UUID> roleIdsWithNull = Arrays.asList(testRoleId, null, UUID.randomUUID());
        List<UUID> expected = Arrays.asList(testRoleId, roleIdsWithNull.get(2));
        when(userRoleMapper.batchInsert(testUserId, expected, testCreateBy, testTenantId)).thenReturn(2);

        // Act
        int result = service.batchInsertUserRoles(testUserId, roleIdsWithNull, testCreateBy);

        // Assert
        assertEquals(2, result);
        verify(userRoleMapper).batchInsert(testUserId, expected, testCreateBy, testTenantId);
    }

    @Test
    void batchInsertUserRoles_WithDuplicateRoleIds_DeduplicatesBeforeInsert() {
        // Arrange：重复角色不应产生重复授权
        List<UUID> duplicated = Arrays.asList(testRoleId, UUID.randomUUID(), testRoleId);
        List<UUID> expected = Arrays.asList(testRoleId, duplicated.get(1));
        when(userRoleMapper.batchInsert(testUserId, expected, testCreateBy, testTenantId)).thenReturn(2);

        // Act
        int result = service.batchInsertUserRoles(testUserId, duplicated, testCreateBy);

        // Assert
        assertEquals(2, result);
        verify(userRoleMapper).batchInsert(testUserId, expected, testCreateBy, testTenantId);
    }

    @Test
    void batchInsertUserRoles_WithoutTenantContext_ThrowsBusinessException() {
        // Arrange
        TenantContextHolder.clear();

        // Act & Assert
        BusinessException exception = assertThrows(BusinessException.class,
                () -> service.batchInsertUserRoles(testUserId, testRoleIds, testCreateBy));

        assertEquals(ResultCode.TENANT_CONTEXT_MISSING.getCode(), exception.getCode());
        verify(userRoleMapper, never()).batchInsert(any(), anyList(), any(), any());
    }

    @Test
    void batchInsertTemporaryUserRoles_WithValidParameters_ReturnsInsertedCount() {
        // Arrange
        when(userRoleMapper.batchInsertTemporary(
                testUserId, testRoleIds, testEffectiveTime, testExpireTime, testCreateBy, testTenantId
        )).thenReturn(3);

        // Act
        int result = service.batchInsertTemporaryUserRoles(
                testUserId, testRoleIds, testEffectiveTime, testExpireTime, testCreateBy
        );

        // Assert
        assertEquals(3, result);
        verify(userRoleMapper).batchInsertTemporary(
                testUserId, testRoleIds, testEffectiveTime, testExpireTime, testCreateBy, testTenantId
        );
    }

    @Test
    void batchInsertTemporaryUserRoles_WithNullUserId_ReturnsZero() {
        // Act
        int result = service.batchInsertTemporaryUserRoles(
                null, testRoleIds, testEffectiveTime, testExpireTime, testCreateBy
        );

        // Assert
        assertEquals(0, result);
        verify(userRoleMapper, never()).batchInsertTemporary(any(), anyList(), any(), any(), any(), any());
    }

    @Test
    void batchInsertTemporaryUserRoles_WithNullRoleIds_ReturnsZero() {
        // Act
        int result = service.batchInsertTemporaryUserRoles(
                testUserId, null, testEffectiveTime, testExpireTime, testCreateBy
        );

        // Assert
        assertEquals(0, result);
        verify(userRoleMapper, never()).batchInsertTemporary(any(), anyList(), any(), any(), any(), any());
    }

    @Test
    void batchInsertTemporaryUserRoles_WithEmptyRoleIds_ReturnsZero() {
        // Act
        int result = service.batchInsertTemporaryUserRoles(
                testUserId, Collections.emptyList(), testEffectiveTime, testExpireTime, testCreateBy
        );

        // Assert
        assertEquals(0, result);
        verify(userRoleMapper, never()).batchInsertTemporary(any(), anyList(), any(), any(), any(), any());
    }

    @Test
    void batchInsertTemporaryUserRoles_WithNullEffectiveTime_CallsMapper() {
        // Arrange
        when(userRoleMapper.batchInsertTemporary(
                testUserId, testRoleIds, null, testExpireTime, testCreateBy, testTenantId
        )).thenReturn(3);

        // Act
        int result = service.batchInsertTemporaryUserRoles(
                testUserId, testRoleIds, null, testExpireTime, testCreateBy
        );

        // Assert
        assertEquals(3, result);
        verify(userRoleMapper).batchInsertTemporary(
                testUserId, testRoleIds, null, testExpireTime, testCreateBy, testTenantId
        );
    }

    @Test
    void batchInsertTemporaryUserRoles_WithFutureExpireTime_Success() {
        // Arrange
        LocalDateTime futureTime = LocalDateTime.now().plusYears(1);
        when(userRoleMapper.batchInsertTemporary(
                testUserId, testRoleIds, testEffectiveTime, futureTime, testCreateBy, testTenantId
        )).thenReturn(3);

        // Act
        int result = service.batchInsertTemporaryUserRoles(
                testUserId, testRoleIds, testEffectiveTime, futureTime, testCreateBy
        );

        // Assert
        assertEquals(3, result);
        verify(userRoleMapper).batchInsertTemporary(
                testUserId, testRoleIds, testEffectiveTime, futureTime, testCreateBy, testTenantId
        );
    }

    @Test
    void batchInsertTemporaryUserRoles_WithNullAndDuplicateRoleIds_NormalizesBeforeInsert() {
        // Arrange
        List<UUID> mixed = Arrays.asList(testRoleId, null, testRoleId);
        List<UUID> expected = Collections.singletonList(testRoleId);
        when(userRoleMapper.batchInsertTemporary(
                testUserId, expected, testEffectiveTime, testExpireTime, testCreateBy, testTenantId
        )).thenReturn(1);

        // Act
        int result = service.batchInsertTemporaryUserRoles(
                testUserId, mixed, testEffectiveTime, testExpireTime, testCreateBy
        );

        // Assert
        assertEquals(1, result);
        verify(userRoleMapper).batchInsertTemporary(
                testUserId, expected, testEffectiveTime, testExpireTime, testCreateBy, testTenantId
        );
    }

    @Test
    void batchInsertTemporaryUserRoles_WithoutTenantContext_ThrowsBusinessException() {
        // Arrange
        TenantContextHolder.clear();

        // Act & Assert
        BusinessException exception = assertThrows(BusinessException.class,
                () -> service.batchInsertTemporaryUserRoles(
                        testUserId, testRoleIds, testEffectiveTime, testExpireTime, testCreateBy));

        assertEquals(ResultCode.TENANT_CONTEXT_MISSING.getCode(), exception.getCode());
        verify(userRoleMapper, never()).batchInsertTemporary(any(), anyList(), any(), any(), any(), any());
    }

    @Test
    void deleteUserRoles_WithValidUserId_ReturnsDeletedCount() {
        // Arrange
        when(userRoleMapper.deleteByUserId(testUserId)).thenReturn(5);

        // Act
        int result = service.deleteUserRoles(testUserId);

        // Assert
        assertEquals(5, result);
        verify(userRoleMapper).deleteByUserId(testUserId);
    }

    @Test
    void deleteUserRoles_WithNullUserId_ReturnsZero() {
        // Act
        int result = service.deleteUserRoles(null);

        // Assert
        assertEquals(0, result);
        verify(userRoleMapper, never()).deleteByUserId(any());
    }

    @Test
    void deleteUserRoles_NoRolesToDelete_ReturnsZero() {
        // Arrange
        when(userRoleMapper.deleteByUserId(testUserId)).thenReturn(0);

        // Act
        int result = service.deleteUserRoles(testUserId);

        // Assert
        assertEquals(0, result);
        verify(userRoleMapper).deleteByUserId(testUserId);
    }

    @Test
    void deleteUserRoles_WithoutTenantContext_ThrowsBusinessException() {
        // Arrange：租户上下文缺失时必须快速失败，否则会写出跨租户数据
        TenantContextHolder.clear();

        // Act & Assert
        BusinessException exception = assertThrows(BusinessException.class,
                () -> service.deleteUserRoles(testUserId));

        assertEquals(ResultCode.TENANT_CONTEXT_MISSING.getCode(), exception.getCode());
        verify(userRoleMapper, never()).deleteByUserId(any());
    }

    // ========================================
    // 临时角色管理写操作测试
    // ========================================

    @Test
    void extendTemporaryRole_WithValidParameters_ReturnsUpdatedCount() {
        // Arrange
        LocalDateTime newExpireTime = LocalDateTime.now().plusDays(60);
        when(userRoleMapper.extendTemporaryRole(testUserId, testRoleId, newExpireTime)).thenReturn(1);

        // Act
        int result = service.extendTemporaryRole(testUserId, testRoleId, newExpireTime);

        // Assert
        assertEquals(1, result);
        verify(userRoleMapper).extendTemporaryRole(testUserId, testRoleId, newExpireTime);
    }

    @Test
    void extendTemporaryRole_WithNullUserId_ReturnsZero() {
        // Act
        int result = service.extendTemporaryRole(null, testRoleId, testExpireTime);

        // Assert
        assertEquals(0, result);
        verify(userRoleMapper, never()).extendTemporaryRole(any(), any(), any());
    }

    @Test
    void extendTemporaryRole_WithNullRoleId_ReturnsZero() {
        // Act
        int result = service.extendTemporaryRole(testUserId, null, testExpireTime);

        // Assert
        assertEquals(0, result);
        verify(userRoleMapper, never()).extendTemporaryRole(any(), any(), any());
    }

    @Test
    void extendTemporaryRole_WithNullExpireTime_ReturnsZero() {
        // Act
        int result = service.extendTemporaryRole(testUserId, testRoleId, null);

        // Assert
        assertEquals(0, result);
        verify(userRoleMapper, never()).extendTemporaryRole(any(), any(), any());
    }

    @Test
    void extendTemporaryRole_RoleNotFound_ReturnsZero() {
        // Arrange
        when(userRoleMapper.extendTemporaryRole(testUserId, testRoleId, testExpireTime)).thenReturn(0);

        // Act
        int result = service.extendTemporaryRole(testUserId, testRoleId, testExpireTime);

        // Assert
        assertEquals(0, result);
        verify(userRoleMapper).extendTemporaryRole(testUserId, testRoleId, testExpireTime);
    }

    @Test
    void extendTemporaryRole_WithFarFutureDate_Success() {
        // Arrange
        LocalDateTime farFuture = LocalDateTime.now().plusYears(10);
        when(userRoleMapper.extendTemporaryRole(testUserId, testRoleId, farFuture)).thenReturn(1);

        // Act
        int result = service.extendTemporaryRole(testUserId, testRoleId, farFuture);

        // Assert
        assertEquals(1, result);
        verify(userRoleMapper).extendTemporaryRole(testUserId, testRoleId, farFuture);
    }

    @Test
    void extendTemporaryRole_WithoutTenantContext_ThrowsBusinessException() {
        // Arrange
        TenantContextHolder.clear();

        // Act & Assert
        BusinessException exception = assertThrows(BusinessException.class,
                () -> service.extendTemporaryRole(testUserId, testRoleId, testExpireTime));

        assertEquals(ResultCode.TENANT_CONTEXT_MISSING.getCode(), exception.getCode());
        verify(userRoleMapper, never()).extendTemporaryRole(any(), any(), any());
    }

    @Test
    void terminateTemporaryRole_WithValidParameters_ReturnsUpdatedCount() {
        // Arrange
        when(userRoleMapper.terminateTemporaryRole(testUserId, testRoleId)).thenReturn(1);

        // Act
        int result = service.terminateTemporaryRole(testUserId, testRoleId);

        // Assert
        assertEquals(1, result);
        verify(userRoleMapper).terminateTemporaryRole(testUserId, testRoleId);
    }

    @Test
    void terminateTemporaryRole_WithNullUserId_ReturnsZero() {
        // Act
        int result = service.terminateTemporaryRole(null, testRoleId);

        // Assert
        assertEquals(0, result);
        verify(userRoleMapper, never()).terminateTemporaryRole(any(), any());
    }

    @Test
    void terminateTemporaryRole_WithNullRoleId_ReturnsZero() {
        // Act
        int result = service.terminateTemporaryRole(testUserId, null);

        // Assert
        assertEquals(0, result);
        verify(userRoleMapper, never()).terminateTemporaryRole(any(), any());
    }

    @Test
    void terminateTemporaryRole_RoleNotFound_ReturnsZero() {
        // Arrange
        when(userRoleMapper.terminateTemporaryRole(testUserId, testRoleId)).thenReturn(0);

        // Act
        int result = service.terminateTemporaryRole(testUserId, testRoleId);

        // Assert
        assertEquals(0, result);
        verify(userRoleMapper).terminateTemporaryRole(testUserId, testRoleId);
    }

    @Test
    void terminateTemporaryRole_AlreadyTerminated_ReturnsZero() {
        // Arrange
        when(userRoleMapper.terminateTemporaryRole(testUserId, testRoleId)).thenReturn(0);

        // Act
        int result = service.terminateTemporaryRole(testUserId, testRoleId);

        // Assert
        assertEquals(0, result);
        verify(userRoleMapper).terminateTemporaryRole(testUserId, testRoleId);
    }

    @Test
    void terminateTemporaryRole_WithoutTenantContext_ThrowsBusinessException() {
        // Arrange
        TenantContextHolder.clear();

        // Act & Assert
        BusinessException exception = assertThrows(BusinessException.class,
                () -> service.terminateTemporaryRole(testUserId, testRoleId));

        assertEquals(ResultCode.TENANT_CONTEXT_MISSING.getCode(), exception.getCode());
        verify(userRoleMapper, never()).terminateTemporaryRole(any(), any());
    }

    // ========================================
    // 事务回滚测试
    // ========================================

    @Test
    void batchInsertUserRoles_ThrowsException_ShouldRollback() {
        // Arrange
        when(userRoleMapper.batchInsert(testUserId, testRoleIds, testCreateBy, testTenantId))
                .thenThrow(new RuntimeException("Database error"));

        // Act & Assert
        assertThrows(RuntimeException.class, () ->
                service.batchInsertUserRoles(testUserId, testRoleIds, testCreateBy)
        );

        verify(userRoleMapper).batchInsert(testUserId, testRoleIds, testCreateBy, testTenantId);
    }

    @Test
    void deleteUserRoles_ThrowsException_ShouldRollback() {
        // Arrange
        when(userRoleMapper.deleteByUserId(testUserId))
                .thenThrow(new RuntimeException("Database error"));

        // Act & Assert
        assertThrows(RuntimeException.class, () ->
                service.deleteUserRoles(testUserId)
        );

        verify(userRoleMapper).deleteByUserId(testUserId);
    }

    // ========================================
    // 边界条件测试
    // ========================================

    @Test
    void batchInsertUserRoles_WithLargeNumberOfRoles_Success() {
        // Arrange
        List<UUID> manyRoles = Arrays.asList(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                UUID.randomUUID() // 10 roles
        );
        when(userRoleMapper.batchInsert(testUserId, manyRoles, testCreateBy, testTenantId)).thenReturn(10);

        // Act
        int result = service.batchInsertUserRoles(testUserId, manyRoles, testCreateBy);

        // Assert
        assertEquals(10, result);
        verify(userRoleMapper).batchInsert(testUserId, manyRoles, testCreateBy, testTenantId);
    }

    @Test
    void batchInsertTemporaryUserRoles_WithSameEffectiveAndExpireTime_Success() {
        // Arrange
        LocalDateTime sameTime = LocalDateTime.now().plusDays(1);
        when(userRoleMapper.batchInsertTemporary(
                testUserId, testRoleIds, sameTime, sameTime, testCreateBy, testTenantId
        )).thenReturn(3);

        // Act
        int result = service.batchInsertTemporaryUserRoles(
                testUserId, testRoleIds, sameTime, sameTime, testCreateBy
        );

        // Assert
        assertEquals(3, result);
        verify(userRoleMapper).batchInsertTemporary(
                testUserId, testRoleIds, sameTime, sameTime, testCreateBy, testTenantId
        );
    }

    @Test
    void extendTemporaryRole_ExtendingByOneDay_Success() {
        // Arrange
        LocalDateTime tomorrow = LocalDateTime.now().plusDays(1);
        when(userRoleMapper.extendTemporaryRole(testUserId, testRoleId, tomorrow)).thenReturn(1);

        // Act
        int result = service.extendTemporaryRole(testUserId, testRoleId, tomorrow);

        // Assert
        assertEquals(1, result);
        verify(userRoleMapper).extendTemporaryRole(testUserId, testRoleId, tomorrow);
    }

    @Test
    void invalidArgumentsAreLoggedAsWarning() {
        // Act：缺参时不做任何写入，但必须留下 WARN 线索
        service.batchInsertUserRoles(null, testRoleIds, testCreateBy);
        service.deleteUserRoles(null);
        service.extendTemporaryRole(testUserId, null, testExpireTime);
        service.terminateTemporaryRole(null, testRoleId);

        // Assert
        assertTrue(appender.list.stream().allMatch(event -> event.getLevel() == Level.WARN),
                "缺参调用应记录 WARN 日志");
        assertEquals(4, appender.list.size());
    }

    @Test
    void writeOperationsAreAnnotatedWithMasterAndTimed() {
        // Act & Assert：写操作必须走主库，并暴露统一的耗时指标
        Method[] methods = UserRoleCrossDatabaseCommandService.class.getDeclaredMethods();
        long writeMethods = Arrays.stream(methods)
                .filter(method -> java.lang.reflect.Modifier.isPublic(method.getModifiers()))
                .peek(method -> {
                    assertNotNull(method.getAnnotation(Master.class),
                            method.getName() + " 缺少 @Master 注解");
                    assertNotNull(method.getAnnotation(Timed.class),
                            method.getName() + " 缺少 @Timed 注解");
                })
                .count();

        assertEquals(5, writeMethods, "写方法数量应与文档保持一致");
    }
}
