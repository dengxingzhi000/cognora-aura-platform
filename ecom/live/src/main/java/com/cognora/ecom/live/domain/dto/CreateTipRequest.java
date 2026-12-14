package com.cognora.ecom.live.domain.dto;

import lombok.Data;

/**
 * 创建打赏请求。金额不接受客户端传入，由服务端按礼物单价 × 数量计算。
 */
@Data
public class CreateTipRequest {

    private Long giftId;

    private Integer quantity;

    /** 支付渠道，透传给 ecom-payment，例如 ALIPAY / WECHAT。 */
    private String paymentChannel;

    private String message;

    /** 可选幂等键：同一用户重试时返回同一笔打赏与支付单。 */
    private String idempotencyKey;
}
