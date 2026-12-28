package com.cognora.ecom.live.realtime;

/**
 * 直播实时事件类型（与 Phase 2 实时网关的事件映射一一对应）。
 */
public enum LiveEventType {
    MESSAGE,
    VIEWER_COUNT,
    LIKE,
    ROOM_STATUS,
    PRODUCT_PIN
}
