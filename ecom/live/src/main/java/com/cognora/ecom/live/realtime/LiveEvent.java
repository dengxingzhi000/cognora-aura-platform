package com.cognora.ecom.live.realtime;

import java.time.Instant;

/**
 * 直播实时事件信封，发布到 Redis Pub/Sub 频道 {@code live:events:{tenantId}:{roomId}}。
 *
 * @param eventId    事件 ID（UUID，内部去重/日志）
 * @param type       事件类型
 * @param tenantId   租户 ID
 * @param roomId     直播间 ID
 * @param occurredAt 事件发生时间
 * @param payload    事件载荷（具体类型由 {@code type} 决定）
 */
public record LiveEvent(
        String eventId,
        LiveEventType type,
        String tenantId,
        Long roomId,
        Instant occurredAt,
        Object payload
) {
}
