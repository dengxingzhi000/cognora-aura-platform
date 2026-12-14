package com.cognora.ecom.live.service.impl;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.cognora.ecom.live.domain.LiveStatuses;
import com.cognora.ecom.live.domain.dto.CreateTipRequest;
import com.cognora.ecom.live.domain.dto.TipPaidRequest;
import com.cognora.ecom.live.domain.entity.LiveGift;
import com.cognora.ecom.live.domain.entity.LiveMessage;
import com.cognora.ecom.live.domain.entity.LiveRoom;
import com.cognora.ecom.live.domain.entity.LiveTip;
import com.cognora.ecom.live.mapper.LiveGiftMapper;
import com.cognora.ecom.live.mapper.LiveMessageMapper;
import com.cognora.ecom.live.mapper.LiveRoomMapper;
import com.cognora.ecom.live.mapper.LiveTipMapper;
import com.cognora.ecom.payment.api.PaymentDubboService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LiveTipServiceImplTest {

    @Mock
    private LiveTipMapper tipMapper;
    @Mock
    private LiveRoomMapper roomMapper;
    @Mock
    private LiveGiftMapper giftMapper;
    @Mock
    private LiveMessageMapper messageMapper;
    @Mock
    private PaymentDubboService paymentDubboService;

    private LiveTipServiceImpl tipService;

    @BeforeEach
    void setUp() {
        tipService = new LiveTipServiceImpl(roomMapper, giftMapper, messageMapper);
        ReflectionTestUtils.setField(tipService, "baseMapper", tipMapper);
        ReflectionTestUtils.setField(tipService, "paymentDubboService", paymentDubboService);
    }

    @Test
    void createTipComputesAmountAndCreatesPaymentOrder() {
        when(roomMapper.selectById(1L))
                .thenReturn(new LiveRoom().setId(1L).setStatus(LiveStatuses.ROOM_LIVE));
        when(giftMapper.selectById(5L)).thenReturn(new LiveGift()
                .setId(5L).setName("火箭").setPrice(new BigDecimal("66.00")).setEnabled(true));
        when(tipMapper.insert(any(LiveTip.class))).thenReturn(1);
        when(paymentDubboService.createPayment(anyString(), eq("user-1"),
                eq(new BigDecimal("132.00")), eq("ALIPAY"))).thenReturn("PAY-1");
        when(tipMapper.updateById(any(LiveTip.class))).thenReturn(1);

        CreateTipRequest request = new CreateTipRequest();
        request.setGiftId(5L);
        request.setQuantity(2);
        request.setPaymentChannel("ALIPAY");

        LiveTip tip = tipService.createTip(1L, request, "user-1");

        assertEquals(new BigDecimal("132.00"), tip.getAmount());
        assertEquals("PAY-1", tip.getPaymentNo());
        assertEquals(LiveStatuses.TIP_PENDING, tip.getStatus());
        assertTrue(tip.getTipNo().startsWith(LiveTipServiceImpl.LIVE_TIP_ORDER_PREFIX));
    }

    @Test
    void createTipRejectsRoomThatIsNotLive() {
        when(roomMapper.selectById(1L))
                .thenReturn(new LiveRoom().setId(1L).setStatus(LiveStatuses.ROOM_PENDING));
        CreateTipRequest request = new CreateTipRequest();
        request.setGiftId(5L);
        request.setPaymentChannel("ALIPAY");

        assertThrows(IllegalStateException.class,
                () -> tipService.createTip(1L, request, "user-1"));
        verify(paymentDubboService, never()).createPayment(any(), any(), any(), any());
    }

    @Test
    void createTipReusesIdempotentTip() {
        when(roomMapper.selectById(1L))
                .thenReturn(new LiveRoom().setId(1L).setStatus(LiveStatuses.ROOM_LIVE));
        when(giftMapper.selectById(5L)).thenReturn(new LiveGift()
                .setId(5L).setName("火箭").setPrice(new BigDecimal("66.00")).setEnabled(true));
        LiveTip existing = new LiveTip()
                .setTipNo("LIVETIP-EXISTING")
                .setUserId("user-1")
                .setAmount(new BigDecimal("1.00"))
                .setPaymentNo("PAY-EXISTING")
                .setStatus(LiveStatuses.TIP_PENDING);
        when(tipMapper.selectOne(any(Wrapper.class), eq(true))).thenReturn(existing);

        CreateTipRequest request = new CreateTipRequest();
        request.setGiftId(5L);
        request.setQuantity(1);
        request.setPaymentChannel("ALIPAY");
        request.setIdempotencyKey("idem-1");

        LiveTip tip = tipService.createTip(1L, request, "user-1");

        assertEquals("PAY-EXISTING", tip.getPaymentNo());
        verify(tipMapper, never()).insert(any(LiveTip.class));
    }

    @Test
    void markPaidAdvancesTipAndRoomTotals() {
        LiveTip tip = new LiveTip()
                .setTipNo("LIVETIP-1")
                .setRoomId(1L)
                .setGiftName("火箭")
                .setUserId("user-1")
                .setQuantity(1)
                .setAmount(new BigDecimal("66.00"))
                .setPaymentNo("PAY-1")
                .setStatus(LiveStatuses.TIP_PENDING);
        when(tipMapper.selectOne(any(Wrapper.class), eq(true))).thenReturn(tip);
        when(tipMapper.updateById(any(LiveTip.class))).thenReturn(1);
        when(roomMapper.update(any(), any())).thenReturn(1);
        when(messageMapper.insert(any(LiveMessage.class))).thenReturn(1);

        TipPaidRequest request = new TipPaidRequest();
        request.setPaymentNo("PAY-1");
        request.setPaidAmount(new BigDecimal("66.00"));
        request.setTransactionId("TXN-1");

        assertTrue(tipService.markPaid("LIVETIP-1", request));
        assertEquals(LiveStatuses.TIP_PAID, tip.getStatus());
        verify(messageMapper).insert(any(LiveMessage.class));
    }

    @Test
    void markPaidIsIdempotentForAlreadyPaidTip() {
        LiveTip tip = new LiveTip()
                .setTipNo("LIVETIP-1")
                .setRoomId(1L)
                .setAmount(new BigDecimal("66.00"))
                .setStatus(LiveStatuses.TIP_PAID);
        when(tipMapper.selectOne(any(Wrapper.class), eq(true))).thenReturn(tip);

        TipPaidRequest request = new TipPaidRequest();
        request.setPaidAmount(new BigDecimal("66.00"));
        request.setTransactionId("TXN-2");

        assertTrue(tipService.markPaid("LIVETIP-1", request));
        verify(tipMapper, never()).updateById(any(LiveTip.class));
        verify(roomMapper, never()).update(any(), any());
    }

    @Test
    void markPaidRejectsAmountMismatch() {
        LiveTip tip = new LiveTip()
                .setTipNo("LIVETIP-1")
                .setRoomId(1L)
                .setAmount(new BigDecimal("66.00"))
                .setStatus(LiveStatuses.TIP_PENDING);
        when(tipMapper.selectOne(any(Wrapper.class), eq(true))).thenReturn(tip);

        TipPaidRequest request = new TipPaidRequest();
        request.setPaidAmount(new BigDecimal("65.99"));
        request.setTransactionId("TXN-1");

        assertThrows(IllegalStateException.class,
                () -> tipService.markPaid("LIVETIP-1", request));
        verify(tipMapper, never()).updateById(any(LiveTip.class));
    }
}
