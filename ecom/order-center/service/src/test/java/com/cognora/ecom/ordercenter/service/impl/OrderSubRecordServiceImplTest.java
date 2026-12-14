package com.cognora.ecom.ordercenter.service.impl;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.cognora.ecom.ordercenter.domain.entity.OcOrderEvent;
import com.cognora.ecom.ordercenter.domain.entity.OcOrderLogistics;
import com.cognora.ecom.ordercenter.domain.entity.OcOrderPayment;
import com.cognora.ecom.ordercenter.domain.entity.OcOrderStateHistory;
import com.cognora.ecom.ordercenter.mapper.OcOrderEventMapper;
import com.cognora.ecom.ordercenter.mapper.OcOrderLogisticsMapper;
import com.cognora.ecom.ordercenter.mapper.OcOrderPaymentMapper;
import com.cognora.ecom.ordercenter.mapper.OcOrderStateHistoryMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OrderSubRecordServiceImplTest {

    @Mock private OcOrderEventMapper eventMapper;
    @Mock private OcOrderPaymentMapper paymentMapper;
    @Mock private OcOrderLogisticsMapper logisticsMapper;
    @Mock private OcOrderStateHistoryMapper stateHistoryMapper;

    private OrderSubRecordServiceImpl subRecordService;

    @BeforeEach
    void setUp() {
        subRecordService = new OrderSubRecordServiceImpl(paymentMapper, logisticsMapper, stateHistoryMapper);
        ReflectionTestUtils.setField(subRecordService, "baseMapper", eventMapper);
    }

    @Test
    void listsThePaymentsOfAnOrder() {
        OcOrderPayment payment = new OcOrderPayment().setOrderNo("OC-1").setPaymentNo("PAY-1");
        when(paymentMapper.selectList(any(Wrapper.class))).thenReturn(List.of(payment));

        List<OcOrderPayment> result = subRecordService.listPayments("OC-1");

        assertEquals(1, result.size());
        assertSame(payment, result.get(0));
        verify(paymentMapper).selectList(any(Wrapper.class));
    }

    @Test
    void rejectsPaymentWithoutOrderNo() {
        assertThrows(IllegalArgumentException.class,
                () -> subRecordService.recordPayment(new OcOrderPayment().setPaymentNo("PAY-1")));

        verify(paymentMapper, never()).insert(any(OcOrderPayment.class));
    }

    @Test
    void fillsCreatedAtAndStatusOnPayment() {
        when(paymentMapper.insert(any(OcOrderPayment.class))).thenReturn(1);

        OcOrderPayment recorded = subRecordService.recordPayment(
                new OcOrderPayment().setOrderNo("OC-1").setPaymentNo("PAY-1"));

        assertNotNull(recorded.getCreatedAt());
        assertEquals(1, recorded.getStatus());
        verify(paymentMapper).insert(any(OcOrderPayment.class));
    }

    @Test
    void keepsSuppliedCreatedAtAndStatusOnPayment() {
        LocalDateTime createdAt = LocalDateTime.of(2026, 1, 1, 10, 0);
        when(paymentMapper.insert(any(OcOrderPayment.class))).thenReturn(1);

        OcOrderPayment recorded = subRecordService.recordPayment(new OcOrderPayment()
                .setOrderNo("OC-1")
                .setPaymentNo("PAY-1")
                .setCreatedAt(createdAt)
                .setStatus(2));

        assertEquals(createdAt, recorded.getCreatedAt());
        assertEquals(2, recorded.getStatus());
    }

    @Test
    void listsTheLogisticsOfAnOrder() {
        OcOrderLogistics logistics = new OcOrderLogistics().setOrderNo("OC-1").setLogisticsNo("LG-1");
        when(logisticsMapper.selectList(any(Wrapper.class))).thenReturn(List.of(logistics));

        List<OcOrderLogistics> result = subRecordService.listLogistics("OC-1");

        assertEquals(1, result.size());
        assertSame(logistics, result.get(0));
        verify(logisticsMapper).selectList(any(Wrapper.class));
    }

    @Test
    void rejectsLogisticsWithoutOrderNo() {
        assertThrows(IllegalArgumentException.class,
                () -> subRecordService.recordLogistics(new OcOrderLogistics().setLogisticsNo("LG-1")));

        verify(logisticsMapper, never()).insert(any(OcOrderLogistics.class));
    }

    @Test
    void fillsCreatedAtAndStatusOnLogistics() {
        when(logisticsMapper.insert(any(OcOrderLogistics.class))).thenReturn(1);

        OcOrderLogistics recorded = subRecordService.recordLogistics(
                new OcOrderLogistics().setOrderNo("OC-1").setLogisticsNo("LG-1"));

        assertNotNull(recorded.getCreatedAt());
        assertEquals(1, recorded.getStatus());
        verify(logisticsMapper).insert(any(OcOrderLogistics.class));
    }

    @Test
    void listsTheStateHistoryOfAnOrder() {
        OcOrderStateHistory history = new OcOrderStateHistory().setOrderNo("OC-1").setToState("PAID");
        when(stateHistoryMapper.selectList(any(Wrapper.class))).thenReturn(List.of(history));

        List<OcOrderStateHistory> result = subRecordService.listStateHistory("OC-1");

        assertEquals(1, result.size());
        assertSame(history, result.get(0));
        verify(stateHistoryMapper).selectList(any(Wrapper.class));
    }

    @Test
    void rejectsStateChangeWithoutOrderNo() {
        assertThrows(IllegalArgumentException.class,
                () -> subRecordService.appendStateChange(" ", "CREATED", "PAID", "tester", "paid"));

        verify(stateHistoryMapper, never()).insert(any(OcOrderStateHistory.class));
    }

    @Test
    void rejectsStateChangeWithoutTargetState() {
        assertThrows(IllegalArgumentException.class,
                () -> subRecordService.appendStateChange("OC-1", "CREATED", " ", "tester", "paid"));

        verify(stateHistoryMapper, never()).insert(any(OcOrderStateHistory.class));
    }

    @Test
    void appendsAStateChange() {
        when(stateHistoryMapper.insert(any(OcOrderStateHistory.class))).thenReturn(1);

        OcOrderStateHistory history = subRecordService.appendStateChange(
                "OC-1", "CREATED", "PAID", "tester", "customer paid");

        assertEquals("OC-1", history.getOrderNo());
        assertEquals("CREATED", history.getFromState());
        assertEquals("PAID", history.getToState());
        assertEquals("tester", history.getOperator());
        assertEquals("customer paid", history.getReason());
        assertNotNull(history.getCreatedAt());
        verify(stateHistoryMapper).insert(any(OcOrderStateHistory.class));
    }

    @Test
    void listsTheEventsOfAnOrder() {
        OcOrderEvent event = new OcOrderEvent().setOrderNo("OC-1").setEventType("ORDER_PAID");
        when(eventMapper.selectList(any(Wrapper.class))).thenReturn(List.of(event));

        List<OcOrderEvent> result = subRecordService.listEvents("OC-1");

        assertEquals(1, result.size());
        assertSame(event, result.get(0));
        verify(eventMapper).selectList(any(Wrapper.class));
    }

    @Test
    void rejectsEventWithoutOrderNo() {
        assertThrows(IllegalArgumentException.class,
                () -> subRecordService.appendEvent(" ", "EV-1", "ORDER_PAID", Map.of()));

        verify(eventMapper, never()).insert(any(OcOrderEvent.class));
    }

    @Test
    void rejectsEventWithoutEventType() {
        assertThrows(IllegalArgumentException.class,
                () -> subRecordService.appendEvent("OC-1", "EV-1", " ", Map.of()));

        verify(eventMapper, never()).insert(any(OcOrderEvent.class));
    }

    @Test
    void returnsTheExistingEventWhenTheIdIsReplayed() {
        OcOrderEvent existing = new OcOrderEvent().setId(5L).setEventId("EV-1").setVersion(1);
        when(eventMapper.selectOne(any(Wrapper.class), eq(true))).thenReturn(existing);

        OcOrderEvent event = subRecordService.appendEvent("OC-1", "EV-1", "ORDER_PAID", Map.of());

        assertSame(existing, event);
        verify(eventMapper, never()).insert(any(OcOrderEvent.class));
    }

    @Test
    void appendsANewEventWithTheNextVersion() {
        when(eventMapper.selectOne(any(Wrapper.class), eq(true))).thenReturn(null);
        when(eventMapper.selectCount(any(Wrapper.class))).thenReturn(2L);
        when(eventMapper.insert(any(OcOrderEvent.class))).thenReturn(1);

        OcOrderEvent event = subRecordService.appendEvent("OC-1", "EV-2", "ORDER_PAID", Map.of("amount", 10));

        assertEquals("EV-2", event.getEventId());
        assertEquals("OC-1", event.getOrderNo());
        assertEquals("ORDER_PAID", event.getEventType());
        assertEquals(3, event.getVersion());
        assertNotNull(event.getCreatedAt());
        verify(eventMapper).insert(any(OcOrderEvent.class));
    }

    @Test
    void generatesAnEventIdWhenNoneIsSupplied() {
        when(eventMapper.selectOne(any(Wrapper.class), eq(true))).thenReturn(null);
        when(eventMapper.selectCount(any(Wrapper.class))).thenReturn(0L);
        when(eventMapper.insert(any(OcOrderEvent.class))).thenReturn(1);

        OcOrderEvent event = subRecordService.appendEvent("OC-1", null, "ORDER_PAID", Map.of());

        assertNotNull(event.getEventId());
        assertTrue(event.getEventId().length() > 0);
        assertEquals(1, event.getVersion());
    }

    @Test
    void pagesTheEventsWithOrderNoAndTypeFilters() {
        Page<OcOrderEvent> mapperPage = new Page<>(1, 10);
        when(eventMapper.selectPage(any(Page.class), any())).thenReturn(mapperPage);

        Page<OcOrderEvent> result = subRecordService.pageEvents(1, 10, "OC-1", "ORDER_PAID");

        assertSame(mapperPage, result);
        verify(eventMapper).selectPage(any(Page.class), any());
    }

    @Test
    void pagesTheEventsWithoutFilters() {
        Page<OcOrderEvent> mapperPage = new Page<>(2, 20);
        when(eventMapper.selectPage(any(Page.class), any())).thenReturn(mapperPage);

        Page<OcOrderEvent> result = subRecordService.pageEvents(2, 20, null, null);

        assertSame(mapperPage, result);
    }
}
