package com.cognora.ecom.live.service;

import com.cognora.ecom.live.domain.vo.WsTicketResponse;

/**
 * WebSocket 一次性连接票据签发。
 */
public interface ILiveTicketService {

    WsTicketResponse issue(Long roomId, String userId);
}
