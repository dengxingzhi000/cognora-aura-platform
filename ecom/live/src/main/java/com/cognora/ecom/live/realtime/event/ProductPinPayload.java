package com.cognora.ecom.live.realtime.event;

import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

/**
 * 商品讲解状态变化事件载荷。
 */
public record ProductPinPayload(
        @JsonSerialize(using = ToStringSerializer.class) Long linkId,
        @JsonSerialize(using = ToStringSerializer.class) Long productId,
        boolean pinned
) {
}
