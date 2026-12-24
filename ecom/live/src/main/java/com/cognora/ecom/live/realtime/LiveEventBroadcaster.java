package com.cognora.ecom.live.realtime;

import com.cognora.platform.common.tenant.TenantContextHolder;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.UUID;

/**
 * 直播事件发布器：向 {@code live:events:{tenantId}:{roomId}} 发布 JSON 事件。
 *
 * <p>发布失败只记录 warn 与指标，不向业务抛异常。事务内的业务事件统一使用
 * {@link #publishAfterCommit(LiveEventType, Long, Object)}，保证回滚时不发布。
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class LiveEventBroadcaster {

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    private final LiveMetrics metrics;

    /**
     * 立即发布事件。
     */
    public LiveEvent publish(LiveEventType type, Long roomId, Object payload) {
        LiveEvent event = createEvent(type, roomId, payload);
        send(event);
        return event;
    }

    /**
     * 在事务提交后发布事件；当前无活动事务同步时立即发布。
     */
    public LiveEvent publishAfterCommit(LiveEventType type, Long roomId, Object payload) {
        LiveEvent event = createEvent(type, roomId, payload);
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    send(event);
                }
            });
        } else {
            send(event);
        }
        return event;
    }

    private LiveEvent createEvent(LiveEventType type, Long roomId, Object payload) {
        String tenantId = TenantContextHolder.getRequiredTenantId().toString();
        return new LiveEvent(
                UUID.randomUUID().toString(),
                type,
                tenantId,
                roomId,
                Instant.now(),
                payload
        );
    }

    private void send(LiveEvent event) {
        try {
            String json = objectMapper.writeValueAsString(event);
            redisTemplate.convertAndSend(
                    LiveRedisKeys.eventsChannel(event.tenantId(), event.roomId()), json);
            metrics.eventPublished(event.type());
        } catch (Exception ex) {
            metrics.eventPublishFailed();
            log.warn("Live event publish failed: type={}, roomId={}", event.type(), event.roomId(), ex);
        }
    }
}
