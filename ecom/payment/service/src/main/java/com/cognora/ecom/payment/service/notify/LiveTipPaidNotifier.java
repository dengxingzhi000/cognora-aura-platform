package com.cognora.ecom.payment.service.notify;

import java.math.BigDecimal;

/**
 * 支付成功后向直播服务回写「打赏已支付」的通道。
 *
 * <p>打赏单号以 {@code LIVETIP-} 开头，由 {@code PaymentPaidListener} 按前缀路由到这里。
 * 实现必须走服务间 HMAC 签名通道（ecom-live 的 paid 端点只认签名），不能做成公开端点。</p>
 *
 * <p>失败语义与 {@link OrderPaidNotifier} 一致：不得抛出业务异常打断支付流程，
 * 记录 ERROR 并返回 {@code false}，由对账补偿。</p>
 */
public interface LiveTipPaidNotifier {

    /**
     * @param tipNo         打赏单号（同时是创建支付单时使用的 orderNo）
     * @param paymentNo     支付单号
     * @param paidAmount    渠道实付金额
     * @param transactionId 渠道交易号
     * @param tenantId      支付单所属租户，回调线程可能没有租户上下文
     * @return 通知是否送达并被直播服务接受
     */
    boolean notifyTipPaid(String tipNo, String paymentNo, BigDecimal paidAmount,
                          String transactionId, String tenantId);
}
