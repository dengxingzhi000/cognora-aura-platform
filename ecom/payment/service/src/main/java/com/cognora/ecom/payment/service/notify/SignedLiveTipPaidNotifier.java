package com.cognora.ecom.payment.service.notify;

import com.cognora.platform.common.constant.HttpHeaderConstants;
import com.cognora.platform.common.tenant.TenantContextHolder;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * 通过服务间 HMAC 签名通道回调 ecom-live 的打赏已支付端点。
 *
 * <p>使用的是 {@code platform/common/web} 的 {@code @LoadBalanced RestClient.Builder}，
 * 它挂了签名、租户与令牌透传拦截器；ecom-live 侧
 * {@code InternalEndpointSignatureFilter} 会把这条请求判为已验签的内部调用。</p>
 */
@Slf4j
@Component
public class SignedLiveTipPaidNotifier implements LiveTipPaidNotifier {

    /** ecom-live 在 Nacos 中的注册名。 */
    private static final String LIVE_SERVICE = "http://ecom-live";

    private final RestClient restClient;
    private final boolean enabled;

    public SignedLiveTipPaidNotifier(RestClient.Builder loadBalancedRestClientBuilder,
                                     @Value("${cognora.payment.live-notify.enabled:true}") boolean enabled,
                                     @Value("${cognora.payment.live-notify.base-url:" + LIVE_SERVICE + "}")
                                     String baseUrl) {
        this.enabled = enabled;
        this.restClient = loadBalancedRestClientBuilder.clone().baseUrl(baseUrl).build();
    }

    @Override
    public boolean notifyTipPaid(String tipNo, String paymentNo, BigDecimal paidAmount,
                                 String transactionId, String tenantId) {
        if (!enabled) {
            log.warn("LIVE_TIP_PAID_NOT_DELIVERED tipNo={}, paymentNo={} - "
                    + "cognora.payment.live-notify.enabled=false", safe(tipNo), safe(paymentNo));
            return false;
        }
        if (!StringUtils.hasText(tipNo)) {
            log.warn("Skipping live-tip-paid notification: the payment has no tip number");
            return false;
        }

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("paymentNo", paymentNo);
        body.put("paidAmount", paidAmount);
        body.put("transactionId", transactionId);

        try {
            restClient.post()
                    .uri("/api/v1/live/tips/{tipNo}/paid", tipNo)
                    .contentType(MediaType.APPLICATION_JSON)
                    .headers(headers -> resolveTenant(tenantId)
                            .ifPresent(value -> headers.set(HttpHeaderConstants.TENANT_ID, value)))
                    .body(body)
                    .retrieve()
                    .toBodilessEntity();
            log.info("Live tip advanced to paid: tipNo={}, paymentNo={}", safe(tipNo), safe(paymentNo));
            return true;
        } catch (RuntimeException ex) {
            log.error("Live-tip-paid notification failed: tipNo={}, paymentNo={}: {}",
                    safe(tipNo), safe(paymentNo), safe(ex.getMessage()));
            return false;
        }
    }

    /**
     * 优先使用支付单上的租户；支付渠道回调线程没有租户上下文，不能再依赖 ThreadLocal。
     */
    private static Optional<String> resolveTenant(String tenantId) {
        if (StringUtils.hasText(tenantId)) {
            return Optional.of(tenantId);
        }
        UUID current = TenantContextHolder.getTenantId();
        return current == null ? Optional.empty() : Optional.of(current.toString());
    }

    private static String safe(String value) {
        return (value + "").replace("\r", "_").replace("\n", "_");
    }
}
