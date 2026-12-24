package com.cognora.ecom.live.realtime.event;

/**
 * 在线人数事件载荷。
 */
public record ViewerCountPayload(int online, int peak) {
}
