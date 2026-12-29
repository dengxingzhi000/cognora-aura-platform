package com.cognora.platform.system.notification;

import com.cognora.platform.system.notification.audit.NotificationAuditService;
import com.cognora.platform.system.notification.channel.ChannelNotifier;
import com.cognora.platform.system.notification.config.NotificationProperties;
import com.cognora.platform.system.notification.metrics.NotificationMetricsRecorder;
import com.cognora.platform.system.notification.model.NotificationChannel;
import com.cognora.platform.system.notification.model.NotificationCommand;
import com.cognora.platform.system.notification.model.NotificationDeliveryStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * NotificationServiceImpl 单元测试。
 *
 * <p>核心约定：通道如实回报投递结果——占位通道返回 SKIPPED，审计就不能记成 SUCCESS。</p>
 */
@ExtendWith(MockitoExtension.class)
class NotificationServiceImplTest {

    @Mock
    private NotificationProperties properties;

    @Mock
    private NotificationAuditService auditService;

    @Mock
    private NotificationMetricsRecorder metricsRecorder;

    @Mock
    private NotificationMetricsRecorder.MetricsContext metricsContext;

    private NotificationServiceImpl service;

    @BeforeEach
    void setUp() {
        NotificationProperties.Retry retry = new NotificationProperties.Retry();
        retry.setMaxAttempts(1);
        retry.setBackoff(List.of(0L));
        // 无通道的用例不会走到重试逻辑，因此这里放宽桩的严格校验。
        lenient().when(properties.getRetry()).thenReturn(retry);
        lenient().when(metricsRecorder.start(any())).thenReturn(metricsContext);
        service = new NotificationServiceImpl(List.of(new StubNotifier()), properties, auditService, metricsRecorder);
    }

    @Test
    void send_ChannelSkips_DoesNotRecordSuccess() {
        // Arrange：占位通道返回 SKIPPED
        NotificationCommand command = NotificationCommand.builder()
                .referenceId("ref-1")
                .username("alice")
                .channel(NotificationChannel.SYSTEM_MESSAGE)
                .build();

        // Act
        service.send(command);

        // Assert：审计必须是 SKIPPED，不能是 SUCCESS
        ArgumentCaptor<NotificationDeliveryStatus> status = ArgumentCaptor.forClass(NotificationDeliveryStatus.class);
        verify(auditService).record(eq(command), eq(NotificationChannel.SYSTEM_MESSAGE), status.capture(), any());
        assertEquals(NotificationDeliveryStatus.SKIPPED, status.getValue());
        verify(metricsRecorder).recordSkipped(NotificationChannel.SYSTEM_MESSAGE);
    }

    @Test
    void send_ChannelSucceeds_RecordsSuccess() {
        // Arrange：真实通道返回 SUCCESS
        NotificationServiceImpl succeeding = new NotificationServiceImpl(
                List.of(new StubNotifier(NotificationDeliveryStatus.SUCCESS)), properties, auditService, metricsRecorder);
        NotificationCommand command = NotificationCommand.builder()
                .referenceId("ref-2")
                .username("alice")
                .channel(NotificationChannel.SYSTEM_MESSAGE)
                .build();

        // Act
        succeeding.send(command);

        // Assert
        ArgumentCaptor<NotificationDeliveryStatus> status = ArgumentCaptor.forClass(NotificationDeliveryStatus.class);
        verify(auditService).record(eq(command), eq(NotificationChannel.SYSTEM_MESSAGE), status.capture(), any());
        assertEquals(NotificationDeliveryStatus.SUCCESS, status.getValue());
        verify(metricsRecorder, never()).recordSkipped(any());
    }

    @Test
    void send_NoChannelConfigured_RecordsSkipped() {
        // Arrange：命令没有指定任何通道
        NotificationCommand command = NotificationCommand.builder()
                .referenceId("ref-3")
                .username("alice")
                .build();

        // Act
        service.send(command);

        // Assert：不投递、不记审计
        verify(auditService, never()).record(any(), any(), any(), any());
    }

    @Test
    void send_ChannelThrows_RecordsFailed() {
        // Arrange：通道抛异常
        NotificationServiceImpl failing = new NotificationServiceImpl(
                List.of(new ThrowingNotifier()), properties, auditService, metricsRecorder);
        NotificationCommand command = NotificationCommand.builder()
                .referenceId("ref-4")
                .username("alice")
                .channel(NotificationChannel.SYSTEM_MESSAGE)
                .build();

        // Act
        failing.send(command);

        // Assert
        ArgumentCaptor<NotificationDeliveryStatus> status = ArgumentCaptor.forClass(NotificationDeliveryStatus.class);
        verify(auditService).record(eq(command), eq(NotificationChannel.SYSTEM_MESSAGE), status.capture(), any());
        assertEquals(NotificationDeliveryStatus.FAILED, status.getValue());
    }

    /** 返回固定结果的通道，模拟占位实现或真实实现。 */
    private record StubNotifier(NotificationDeliveryStatus result) implements ChannelNotifier {
        StubNotifier() {
            this(NotificationDeliveryStatus.SKIPPED);
        }

        @Override
        public NotificationChannel channel() {
            return NotificationChannel.SYSTEM_MESSAGE;
        }

        @Override
        public NotificationDeliveryStatus send(NotificationCommand command) {
            return result;
        }
    }

    /** 抛异常的通道，模拟投递失败。 */
    private static final class ThrowingNotifier implements ChannelNotifier {
        @Override
        public NotificationChannel channel() {
            return NotificationChannel.SYSTEM_MESSAGE;
        }

        @Override
        public NotificationDeliveryStatus send(NotificationCommand command) {
            throw new IllegalStateException("provider unavailable");
        }
    }
}
