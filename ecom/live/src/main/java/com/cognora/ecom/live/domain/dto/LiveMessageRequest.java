package com.cognora.ecom.live.domain.dto;

import lombok.Data;

/**
 * 直播间发送互动消息（弹幕）。
 */
@Data
public class LiveMessageRequest {

    private String content;

    private Long productId;
}
