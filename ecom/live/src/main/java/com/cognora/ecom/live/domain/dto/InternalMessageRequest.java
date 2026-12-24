package com.cognora.ecom.live.domain.dto;

import lombok.Data;

/**
 * 内部服务写入直播间弹幕（如系统通知、外部业务事件）的请求。
 */
@Data
public class InternalMessageRequest {

    private String userId;

    private String nickname;

    private String content;

    private String clientMsgId;
}
