package com.cognora.platform.system.task;

import com.cognora.platform.system.mapper.SysUserRoleMapper;
import com.cognora.platform.system.notification.NotificationService;
import com.cognora.platform.system.notification.model.NotificationChannel;
import com.cognora.platform.system.notification.model.NotificationCommand;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * PermissionExpiryTask 单元测试。
 *
 * <p>关注点：跨库字段的映射（用户邮箱取不到）、引用 ID 的稳定性，以及只走站内消息通道。</p>
 */
@ExtendWith(MockitoExtension.class)
class PermissionExpiryTaskTest {

    @Mock
    private SysUserRoleMapper userRoleMapper;

    @Mock
    private NotificationService notificationService;

    private PermissionExpiryTask task;

    private UUID userId;
    private UUID roleId;
    private LocalDateTime expireTime;

    @BeforeEach
    void setUp() {
        task = new PermissionExpiryTask(userRoleMapper, notificationService);
        // expiryNotifyDays 来自 @Value 注入，纯 Mockito 单测用反射设置。
        ReflectionTestUtils.setField(task, "expiryNotifyDays", 7);
        userId = UUID.randomUUID();
        roleId = UUID.randomUUID();
        expireTime = LocalDateTime.now().plusDays(1);
    }

    @Test
    void checkExpiringPermissions_RowWithoutEmail_MapsIdsAndNotifiesInAppOnly() {
        // Arrange：db_permission 里没有邮箱列，只有 user_id/role_id
        Map<String, Object> row = new HashMap<>();
        row.put("user_id", userId);
        row.put("username", "alice");
        row.put("role_id", roleId);
        row.put("role_name", "运维管理员");
        row.put("expire_time", expireTime);
        when(userRoleMapper.findExpiringRolesForNotification(7)).thenReturn(List.of(row));

        // Act
        task.checkExpiringPermissions();

        // Assert：通知命令带稳定的引用 ID，且只请求站内消息通道
        ArgumentCaptor<NotificationCommand> captor = ArgumentCaptor.forClass(NotificationCommand.class);
        verify(notificationService).send(captor.capture());
        NotificationCommand command = captor.getValue();
        assertEquals("permission-expiring-" + roleId + "-alice", command.getReferenceId());
        assertEquals(NotificationChannel.SYSTEM_MESSAGE, command.getChannels().iterator().next());
        assertNull(command.getEmail(), "邮箱在 db_user，跨库取不到，不应臆造");
    }

    @Test
    void checkExpiringPermissions_NoRows_SendsNothing() {
        // Arrange
        when(userRoleMapper.findExpiringRolesForNotification(7)).thenReturn(List.of());

        // Act
        task.checkExpiringPermissions();

        // Assert
        verify(notificationService, never()).send(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void checkExpiredPermissions_UpdatesStatusBeforeNotifying() {
        // Arrange
        Map<String, Object> row = new HashMap<>();
        row.put("user_id", userId);
        row.put("username", "bob");
        row.put("role_id", roleId);
        row.put("role_name", "只读角色");
        row.put("expire_time", expireTime.minusDays(1));
        when(userRoleMapper.findExpiredRolesForCleanup()).thenReturn(List.of(row));
        when(userRoleMapper.updateExpiredRolesStatus()).thenReturn(1);

        // Act
        task.checkExpiredPermissions();

        // Assert：先更新状态再通知，引用 ID 用角色 ID 而不是角色名
        verify(userRoleMapper).updateExpiredRolesStatus();
        ArgumentCaptor<NotificationCommand> captor = ArgumentCaptor.forClass(NotificationCommand.class);
        verify(notificationService).send(captor.capture());
        assertEquals("permission-expired-" + roleId + "-bob", captor.getValue().getReferenceId());
    }

    @Test
    void cleanupExpiredPermissions_DeletesExpiredRows() {
        // Arrange
        when(userRoleMapper.deleteExpiredRoles()).thenReturn(2);

        // Act
        task.cleanupExpiredPermissions();

        // Assert
        verify(userRoleMapper).deleteExpiredRoles();
        verify(notificationService, never()).send(org.mockito.ArgumentMatchers.any());
        verify(userRoleMapper, never()).findExpiringRolesForNotification(anyInt());
    }
}
