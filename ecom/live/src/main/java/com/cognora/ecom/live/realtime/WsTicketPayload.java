package com.cognora.ecom.live.realtime;

/**
 * 写入 Redis 的票据内容；字段名与 Phase 2 实时网关的 {@code WsTicket} 保持一致。
 *
 * @param tenantId 租户 ID
 * @param userId   用户 ID
 * @param roomId   直播间 ID
 * @param exp      过期时间（epoch millis）
 */
public record WsTicketPayload(String tenantId, String userId, Long roomId, long exp) {
}
