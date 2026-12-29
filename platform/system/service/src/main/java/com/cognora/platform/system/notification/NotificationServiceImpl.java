package com.cognora.platform.system.notification;

import com.cognora.platform.system.notification.audit.NotificationAuditService;
import com.cognora.platform.system.notification.channel.ChannelNotifier;
import com.cognora.platform.system.notification.config.NotificationProperties;
import com.cognora.platform.system.notification.model.NotificationChannel;
import com.cognora.platform.system.notification.model.NotificationCommand;
import com.cognora.platform.system.notification.model.NotificationDeliveryStatus;
import com.cognora.platform.system.notification.metrics.NotificationMetricsRecorder;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

@Slf4j
@Service
public class NotificationServiceImpl implements NotificationService {
    private final Map<NotificationChannel, ChannelNotifier> notifierRegistry;
    private final NotificationProperties properties;
    private final NotificationAuditService auditService;
    private final NotificationMetricsRecorder metricsRecorder;

    public NotificationServiceImpl(List<ChannelNotifier> notifiers,
                                   NotificationProperties properties,
                                   NotificationAuditService auditService,
                                   NotificationMetricsRecorder metricsRecorder) {
        this.properties = properties;
        this.auditService = auditService;
        this.metricsRecorder = metricsRecorder;
        this.notifierRegistry = new EnumMap<>(NotificationChannel.class);
        for (ChannelNotifier notifier : notifiers) {
            ChannelNotifier existing = notifierRegistry.put(notifier.channel(), notifier);
            if (existing != null) {
                log.warn("Replacing notifier {} with {} for channel {}",
                        existing.getClass().getSimpleName(),
                        notifier.getClass().getSimpleName(),
                        notifier.channel());
            }
        }
    }

    @Override
    public void send(NotificationCommand command) {
        if (command == null) {
            log.debug("Skip notification: command is null");
            return;
        }
        if (command.getChannels() == null || command.getChannels().isEmpty()) {
            log.debug("Skip notification: no channels defined. refId={}", command.getReferenceId());
            return;
        }

        command.getChannels().forEach(channel -> deliver(channel, command));
    }

    private void deliver(NotificationChannel channel, NotificationCommand command) {
        ChannelNotifier notifier = notifierRegistry.get(channel);
        if (notifier == null) {
            log.warn("No notifier registered for channel {}. refId={}", channel, command.getReferenceId());
            metricsRecorder.recordSkipped(channel);
            auditService.record(command, channel, NotificationDeliveryStatus.SKIPPED,
                    "Channel not configured");
            return;
        }

        DeliveryOutcome outcome = runWithRetry(channel, command, notifier);
        switch (outcome.status()) {
            case SUCCESS -> auditService.record(command, channel, NotificationDeliveryStatus.SUCCESS, null);
            // 通道尚未接入真实实现：没有投递成功，审计不能记成 SUCCESS。
            case SKIPPED -> auditService.record(command, channel, NotificationDeliveryStatus.SKIPPED,
                    "通道未接入真实实现");
            case FAILED -> {
                String errorMessage = outcome.error() != null ? outcome.error().getMessage() : "Unknown error";
                auditService.record(command, channel, NotificationDeliveryStatus.FAILED, errorMessage);
            }
        }
    }

    private DeliveryOutcome runWithRetry(NotificationChannel channel,
                                         NotificationCommand command,
                                         ChannelNotifier notifier) {
        NotificationProperties.Retry retry = properties.getRetry();
        int maxAttempts = Math.max(1, retry.getMaxAttempts());
        List<Long> backoff = retry.getBackoff();
        NotificationMetricsRecorder.MetricsContext metricsContext = metricsRecorder.start(channel);
        Exception lastError = null;

        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            metricsRecorder.recordAttempt(channel);
            try {
                NotificationDeliveryStatus status = notifier.send(command);
                if (status == NotificationDeliveryStatus.SKIPPED) {
                    // 未接入真实实现的通道，重试也不会投递，直接记为跳过。
                    metricsRecorder.recordSkipped(channel);
                    metricsRecorder.recordOutcome(metricsContext, NotificationDeliveryStatus.SKIPPED);
                    return DeliveryOutcome.skipped();
                }
                metricsRecorder.recordOutcome(metricsContext, NotificationDeliveryStatus.SUCCESS);
                return DeliveryOutcome.succeeded();
            } catch (Exception ex) {
                lastError = ex;
                if (attempt == maxAttempts) {
                    log.error("Channel {} failed after {} attempts. refId={}",
                            channel, maxAttempts, command.getReferenceId(), ex);
                    metricsRecorder.recordOutcome(metricsContext, NotificationDeliveryStatus.FAILED);
                    return DeliveryOutcome.failed(ex);
                }
                long sleepMs = resolveBackoff(backoff, attempt - 1);
                log.warn("Channel {} delivery failed (attempt {}). refId={}, retry in {}ms",
                        channel, attempt, command.getReferenceId(), sleepMs, ex);
                metricsRecorder.recordRetry(channel);
                sleep(sleepMs);
            }
        }
        metricsRecorder.recordOutcome(metricsContext, NotificationDeliveryStatus.FAILED);
        return DeliveryOutcome.failed(lastError);
    }

    private long resolveBackoff(List<Long> backoff, int index) {
        if (backoff == null || backoff.isEmpty()) {
            return 0L;
        }
        int safeIndex = Math.min(index, backoff.size() - 1);
        return backoff.get(safeIndex);
    }

    private void sleep(long millis) {
        if (millis <= 0) {
            return;
        }
        try {
            TimeUnit.MILLISECONDS.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** 一次投递的结果：状态 + 失败原因。 */
    private record DeliveryOutcome(NotificationDeliveryStatus status, Exception error) {
        private static DeliveryOutcome succeeded() {
            return new DeliveryOutcome(NotificationDeliveryStatus.SUCCESS, null);
        }

        private static DeliveryOutcome skipped() {
            return new DeliveryOutcome(NotificationDeliveryStatus.SKIPPED, null);
        }

        private static DeliveryOutcome failed(Exception error) {
            return new DeliveryOutcome(NotificationDeliveryStatus.FAILED, error);
        }
    }
}
