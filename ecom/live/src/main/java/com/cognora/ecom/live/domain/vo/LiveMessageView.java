package com.cognora.ecom.live.domain.vo;

import com.cognora.ecom.live.domain.entity.LiveMessage;
import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Data;
import lombok.experimental.Accessors;
import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

import java.time.LocalDateTime;

/**
 * 直播互动消息视图（对外与实时事件载荷共用）。不包含租户字段，
 * 内部写接口回写的 {@code clientMsgId} 仅在非空时序列化。
 */
@Data
@Accessors(chain = true)
public class LiveMessageView {

    @JsonSerialize(using = ToStringSerializer.class)
    private Long id;

    @JsonSerialize(using = ToStringSerializer.class)
    private Long roomId;

    private String userId;

    private String nickname;

    private String content;

    private String type;

    @JsonSerialize(using = ToStringSerializer.class)
    private Long productId;

    private LocalDateTime createdAt;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private String clientMsgId;

    public static LiveMessageView from(LiveMessage message) {
        return new LiveMessageView()
                .setId(message.getId())
                .setRoomId(message.getRoomId())
                .setUserId(message.getUserId())
                .setNickname(message.getNickname())
                .setContent(message.getContent())
                .setType(message.getType())
                .setProductId(message.getProductId())
                .setCreatedAt(message.getCreatedAt());
    }
}
