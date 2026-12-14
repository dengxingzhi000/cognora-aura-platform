package com.cognora.ecom.ordercenter.service.impl;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.cognora.ecom.ordercenter.domain.entity.OcOrder;
import com.cognora.ecom.ordercenter.domain.entity.OcOrderItem;
import com.cognora.ecom.ordercenter.mapper.OcOrderItemMapper;
import com.cognora.ecom.ordercenter.mapper.OcOrderMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OrderCenterServiceImplTest {

    @Mock private OcOrderMapper orderMapper;
    @Mock private OcOrderItemMapper orderItemMapper;

    private OrderCenterServiceImpl orderService;

    @BeforeEach
    void setUp() {
        orderService = new OrderCenterServiceImpl(orderItemMapper);
        ReflectionTestUtils.setField(orderService, "baseMapper", orderMapper);
    }

    @Test
    void createOrderComputesPayableAmountFromItems() {
        OcOrder order = new OcOrder().setOrderNo("ORD-1").setUserId("user-1");
        OcOrderItem item = new OcOrderItem().setQuantity(2).setPrice(new BigDecimal("5.00"));
        when(orderMapper.insert(any(OcOrder.class))).thenReturn(1);

        OcOrder created = orderService.createOrder(order, List.of(item));

        assertEquals(new BigDecimal("10.00"), created.getTotalAmount());
        assertEquals(new BigDecimal("10.00"), created.getPayableAmount());
        assertEquals(1, created.getStatus());
    }

    @Test
    void createOrderRejectsEmptyItems() {
        OcOrder order = new OcOrder().setOrderNo("ORD-1").setUserId("user-1");

        assertThrows(IllegalArgumentException.class,
                () -> orderService.createOrder(order, List.of()));
    }

    @Test
    void createOrderRejectsNegativeItemAmount() {
        OcOrder order = new OcOrder().setOrderNo("ORD-1").setUserId("user-1");
        OcOrderItem item = new OcOrderItem().setQuantity(1).setPayableAmount(new BigDecimal("-1.00"));

        assertThrows(IllegalArgumentException.class,
                () -> orderService.createOrder(order, List.of(item)));
    }

    @Test
    void applyVerifiedPaymentRejectsMissingPayableAmount() {
        OcOrder order = new OcOrder().setOrderNo("ORD-1").setStatus(1);
        when(orderMapper.selectOne(any(Wrapper.class), eq(true))).thenReturn(order);

        assertThrows(IllegalStateException.class,
                () -> orderService.applyVerifiedPayment("ORD-1", "PAY-1", new BigDecimal("10.00"), "TX-1"));
    }

    /**
     * The amount the channel actually charged must equal the order's payable amount. This is the
     * business-level half of the guard: {@code ecom-payment} already compared the callback amount
     * against its own record, and a mismatch here means the verified payment settled something
     * else (another order, or a stale amount).
     */
    @Test
    void applyVerifiedPaymentRejectsAmountMismatch() {
        OcOrder order = new OcOrder().setOrderNo("ORD-1").setStatus(1)
                .setPayableAmount(new BigDecimal("10.00"));
        when(orderMapper.selectOne(any(Wrapper.class), eq(true))).thenReturn(order);

        assertThrows(IllegalStateException.class,
                () -> orderService.applyVerifiedPayment("ORD-1", "PAY-1", new BigDecimal("0.01"), "TX-1"));
    }

    @Test
    void applyVerifiedPaymentRejectsMissingTransactionId() {
        OcOrder order = new OcOrder().setOrderNo("ORD-1").setStatus(1)
                .setPayableAmount(new BigDecimal("10.00"));
        when(orderMapper.selectOne(any(Wrapper.class), eq(true))).thenReturn(order);

        assertThrows(IllegalArgumentException.class,
                () -> orderService.applyVerifiedPayment("ORD-1", "PAY-1", new BigDecimal("10.00"), " "));
    }

    @Test
    void applyVerifiedPaymentMarksOrderPaid() {
        OcOrder order = new OcOrder().setOrderNo("ORD-1").setStatus(1)
                .setPayableAmount(new BigDecimal("10.00"));
        when(orderMapper.selectOne(any(Wrapper.class), eq(true))).thenReturn(order);

        orderService.applyVerifiedPayment("ORD-1", "PAY-1", new BigDecimal("10.00"), "TX-1");

        assertEquals(2, order.getStatus());
        assertEquals(new BigDecimal("10.00"), order.getPaidAmount());
        verify(orderMapper).updateById(order);
    }

    @Test
    void cancelOrderRejectsCompletedOrder() {
        OcOrder order = new OcOrder().setOrderNo("ORD-1").setStatus(7);
        when(orderMapper.selectOne(any(Wrapper.class), eq(true))).thenReturn(order);

        assertThrows(IllegalStateException.class, () -> orderService.cancelOrder("ORD-1", "x"));
    }

    @Test
    void listItemsReturnsRowsForOrder() {
        OcOrderItem item = new OcOrderItem().setId(1L).setOrderNo("ORD-1")
                .setProductName("测试商品").setQuantity(2);
        when(orderItemMapper.selectList(any(Wrapper.class))).thenReturn(List.of(item));

        List<OcOrderItem> items = orderService.listItems("ORD-1");

        assertEquals(1, items.size());
        assertEquals("测试商品", items.get(0).getProductName());
    }

    @Test
    void listItemsRejectsBlankOrderNo() {
        assertThrows(IllegalArgumentException.class, () -> orderService.listItems(" "));
    }

    @Test
    void pageQueryRejectsInvalidPage() {
        assertThrows(IllegalArgumentException.class,
                () -> orderService.pageQuery(0, 20, null, null, null));
    }

    @Test
    void pageQueryRejectsOversizedPageSize() {
        assertThrows(IllegalArgumentException.class,
                () -> orderService.pageQuery(1, 101, null, null, null));
    }
}
