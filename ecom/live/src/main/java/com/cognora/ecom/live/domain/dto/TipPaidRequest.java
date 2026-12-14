package com.cognora.ecom.live.domain.dto;

import lombok.Data;

import java.math.BigDecimal;

/**
 * ecom-payment 在支付渠道验签通过后，通过内部 HMAC 通道回写打赏已支付。
 */
@Data
public class TipPaidRequest {

    private String paymentNo;

    private BigDecimal paidAmount;

    private String transactionId;
}
