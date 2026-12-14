package com.cognora.ecom.payment.service.notify;

import com.cognora.platform.common.constant.HttpHeaderConstants;
import com.cognora.platform.common.tenant.TenantContextHolder;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withNoContent;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;

class SignedLiveTipPaidNotifierTest {

    private static final String LIVE_TIP_PAID_URL =
            "http://live/api/v1/live/tips/LIVETIP-1/paid";

    private MockRestServiceServer server;
    private SignedLiveTipPaidNotifier notifier;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        notifier = new SignedLiveTipPaidNotifier(builder, true, "http://live");
    }

    @AfterEach
    void clearTenantContext() {
        TenantContextHolder.clear();
    }

    @Test
    void sendsTheTenantCarriedByThePaymentEvent() {
        String tenantId = UUID.randomUUID().toString();
        server.expect(requestTo(LIVE_TIP_PAID_URL))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header(HttpHeaderConstants.TENANT_ID, tenantId))
                .andExpect(content().json("""
                        {
                          "paymentNo": "PAY-1",
                          "paidAmount": 66.00,
                          "transactionId": "TXN-1"
                        }
                        """))
                .andRespond(withNoContent());

        assertTrue(notifier.notifyTipPaid(
                "LIVETIP-1", "PAY-1", new BigDecimal("66.00"), "TXN-1", tenantId));
        server.verify();
    }

    @Test
    void fallsBackToTheThreadBoundTenantWhenTheEventHasNone() {
        UUID tenantId = UUID.randomUUID();
        TenantContextHolder.setTenantId(tenantId);
        server.expect(requestTo(LIVE_TIP_PAID_URL))
                .andExpect(header(HttpHeaderConstants.TENANT_ID, tenantId.toString()))
                .andRespond(withNoContent());

        assertTrue(notifier.notifyTipPaid(
                "LIVETIP-1", "PAY-1", new BigDecimal("66.00"), "TXN-1", null));
        server.verify();
    }

    @Test
    void returnsFalseWhenTheLiveServiceRejectsTheCall() {
        server.expect(requestTo(LIVE_TIP_PAID_URL))
                .andRespond(withServerError());

        assertFalse(notifier.notifyTipPaid(
                "LIVETIP-1", "PAY-1", new BigDecimal("66.00"), "TXN-1", "tenant-1"));
        server.verify();
    }

    @Test
    void returnsFalseWhenNotificationIsDisabled() {
        SignedLiveTipPaidNotifier disabled =
                new SignedLiveTipPaidNotifier(RestClient.builder(), false, "http://live");

        assertFalse(disabled.notifyTipPaid(
                "LIVETIP-1", "PAY-1", new BigDecimal("66.00"), "TXN-1", "tenant-1"));
    }
}
