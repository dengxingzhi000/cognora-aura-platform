package com.cognora.ecom.payment.service.notify;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PaymentPaidListenerTest {

    @Mock
    private OrderPaidNotifier orderPaidNotifier;
    @Mock
    private LiveTipPaidNotifier liveTipPaidNotifier;

    @Test
    void routesLiveTipPaymentsToTheLiveService() {
        PaymentPaidListener listener = new PaymentPaidListener(orderPaidNotifier, liveTipPaidNotifier);
        when(liveTipPaidNotifier.notifyTipPaid(
                "LIVETIP-1", "PAY-1", new BigDecimal("66.00"), "TXN-1", "tenant-1"))
                .thenReturn(true);

        listener.onPaymentPaid(new PaymentPaidEvent(
                "LIVETIP-1", "PAY-1", new BigDecimal("66.00"), "TXN-1", "tenant-1"));

        verify(liveTipPaidNotifier).notifyTipPaid(
                "LIVETIP-1", "PAY-1", new BigDecimal("66.00"), "TXN-1", "tenant-1");
        verifyNoInteractions(orderPaidNotifier);
    }

    @Test
    void routesOrdinaryPaymentsToTheOrderCenter() {
        PaymentPaidListener listener = new PaymentPaidListener(orderPaidNotifier, liveTipPaidNotifier);
        when(orderPaidNotifier.notifyOrderPaid(
                "ORD-1", "PAY-1", new BigDecimal("10.00"), "TXN-1"))
                .thenReturn(true);

        listener.onPaymentPaid(new PaymentPaidEvent(
                "ORD-1", "PAY-1", new BigDecimal("10.00"), "TXN-1", "tenant-1"));

        verify(orderPaidNotifier).notifyOrderPaid(
                "ORD-1", "PAY-1", new BigDecimal("10.00"), "TXN-1");
        verifyNoInteractions(liveTipPaidNotifier);
    }

    @Test
    void swallowsLiveNotifierFailureAndKeepsThePaymentSettled() {
        PaymentPaidListener listener = new PaymentPaidListener(orderPaidNotifier, liveTipPaidNotifier);
        when(liveTipPaidNotifier.notifyTipPaid(any(), any(), any(), any(), any()))
                .thenThrow(new IllegalStateException("live service down"));

        listener.onPaymentPaid(new PaymentPaidEvent(
                "LIVETIP-1", "PAY-1", new BigDecimal("66.00"), "TXN-1", "tenant-1"));

        verify(liveTipPaidNotifier).notifyTipPaid(
                "LIVETIP-1", "PAY-1", new BigDecimal("66.00"), "TXN-1", "tenant-1");
        verifyNoInteractions(orderPaidNotifier);
    }
}
