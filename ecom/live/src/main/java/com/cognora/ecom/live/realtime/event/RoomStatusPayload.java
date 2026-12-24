package com.cognora.ecom.live.realtime.event;

import java.time.LocalDateTime;

/**
 * 房间状态变化事件载荷（开播/下播）。
 */
public record RoomStatusPayload(String status, LocalDateTime startedAt, LocalDateTime endedAt) {
}
