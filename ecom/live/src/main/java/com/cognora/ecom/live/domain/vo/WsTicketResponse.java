package com.cognora.ecom.live.domain.vo;

/**
 * WebSocket 一次性连接票据响应。
 *
 * @param ticket    一次性票据（base64url，43 字符）
 * @param expiresIn 有效秒数
 * @param wsPath    实时网关 WebSocket 路径（不含协议与域名）
 */
public record WsTicketResponse(String ticket, long expiresIn, String wsPath) {
}
