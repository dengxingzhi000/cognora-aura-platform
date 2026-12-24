package com.cognora.ecom.live.domain.vo;

/**
 * 直播间在线人数快照。
 *
 * @param online   当前在线连接数（各节点 ZSET 计数之和）
 * @param peak     峰值（至少不小于 online）
 * @param degraded Redis 不可用导致数据不可信时为 true
 */
public record PresenceSnapshot(int online, int peak, boolean degraded) {
}
