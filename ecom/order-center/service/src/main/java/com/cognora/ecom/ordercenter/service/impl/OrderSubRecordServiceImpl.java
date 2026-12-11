package com.cognora.ecom.ordercenter.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.cognora.ecom.ordercenter.domain.entity.OcOrderEvent;
import com.cognora.ecom.ordercenter.domain.entity.OcOrderLogistics;
import com.cognora.ecom.ordercenter.domain.entity.OcOrderPayment;
import com.cognora.ecom.ordercenter.domain.entity.OcOrderStateHistory;
import com.cognora.ecom.ordercenter.mapper.OcOrderEventMapper;
import com.cognora.ecom.ordercenter.mapper.OcOrderLogisticsMapper;
import com.cognora.ecom.ordercenter.mapper.OcOrderPaymentMapper;
import com.cognora.ecom.ordercenter.mapper.OcOrderStateHistoryMapper;
import com.cognora.ecom.ordercenter.service.IOrderSubRecordService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RequiredArgsConstructor
@Slf4j
@Service
public class OrderSubRecordServiceImpl
        extends ServiceImpl<OcOrderEventMapper, OcOrderEvent>
        implements IOrderSubRecordService {

    private final OcOrderPaymentMapper paymentMapper;
    private final OcOrderLogisticsMapper logisticsMapper;
    private final OcOrderStateHistoryMapper stateHistoryMapper;

    @Override
    public List<OcOrderPayment> listPayments(String orderNo) {
        return paymentMapper.selectList(new LambdaQueryWrapper<OcOrderPayment>()
                .eq(OcOrderPayment::getOrderNo, orderNo)
                .orderByDesc(OcOrderPayment::getCreatedAt));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public OcOrderPayment recordPayment(OcOrderPayment payment) {
        requireOrderNo(payment.getOrderNo());
        if (payment.getCreatedAt() == null) {
            payment.setCreatedAt(LocalDateTime.now());
        }
        if (payment.getStatus() == null) {
            payment.setStatus(1);
        }
        paymentMapper.insert(payment);
        log.info("Order payment record created: orderNo={}, paymentNo={}",
                payment.getOrderNo(), payment.getPaymentNo());
        return payment;
    }

    @Override
    public List<OcOrderLogistics> listLogistics(String orderNo) {
        return logisticsMapper.selectList(new LambdaQueryWrapper<OcOrderLogistics>()
                .eq(OcOrderLogistics::getOrderNo, orderNo)
                .orderByDesc(OcOrderLogistics::getCreatedAt));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public OcOrderLogistics recordLogistics(OcOrderLogistics logistics) {
        requireOrderNo(logistics.getOrderNo());
        if (logistics.getCreatedAt() == null) {
            logistics.setCreatedAt(LocalDateTime.now());
        }
        if (logistics.getStatus() == null) {
            logistics.setStatus(1);
        }
        logisticsMapper.insert(logistics);
        return logistics;
    }

    @Override
    public List<OcOrderStateHistory> listStateHistory(String orderNo) {
        return stateHistoryMapper.selectList(new LambdaQueryWrapper<OcOrderStateHistory>()
                .eq(OcOrderStateHistory::getOrderNo, orderNo)
                .orderByAsc(OcOrderStateHistory::getCreatedAt));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public OcOrderStateHistory appendStateChange(String orderNo, String fromState, String toState,
                                                 String operator, String reason) {
        requireOrderNo(orderNo);
        if (!StringUtils.hasText(toState)) {
            throw new IllegalArgumentException("toState must not be blank");
        }
        OcOrderStateHistory history = new OcOrderStateHistory()
                .setOrderNo(orderNo)
                .setFromState(fromState)
                .setToState(toState)
                .setOperator(operator)
                .setReason(reason)
                .setCreatedAt(LocalDateTime.now());
        stateHistoryMapper.insert(history);
        log.info("Order state changed: orderNo={}, {} -> {}", orderNo, fromState, toState);
        return history;
    }

    @Override
    public List<OcOrderEvent> listEvents(String orderNo) {
        return list(new LambdaQueryWrapper<OcOrderEvent>()
                .eq(OcOrderEvent::getOrderNo, orderNo)
                .orderByAsc(OcOrderEvent::getVersion));
    }

    /**
     * 事件按 (orderNo, version) 递增写入；eventId 缺省用 UUID，重复 eventId 幂等返回。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public OcOrderEvent appendEvent(String orderNo, String eventId, String eventType,
                                    Map<String, Object> data) {
        requireOrderNo(orderNo);
        if (!StringUtils.hasText(eventType)) {
            throw new IllegalArgumentException("eventType must not be blank");
        }
        String effectiveId = StringUtils.hasText(eventId) ? eventId : UUID.randomUUID().toString();
        OcOrderEvent existing = getOne(new LambdaQueryWrapper<OcOrderEvent>()
                .eq(OcOrderEvent::getEventId, effectiveId)
                .last("LIMIT 1"));
        if (existing != null) {
            return existing;
        }
        long currentVersion = count(new LambdaQueryWrapper<OcOrderEvent>()
                .eq(OcOrderEvent::getOrderNo, orderNo));
        OcOrderEvent event = new OcOrderEvent()
                .setEventId(effectiveId)
                .setOrderNo(orderNo)
                .setEventType(eventType)
                .setEventDataJson(data)
                .setVersion((int) currentVersion + 1)
                .setCreatedAt(LocalDateTime.now());
        save(event);
        log.info("Order event appended: orderNo={}, type={}, version={}",
                orderNo, eventType, event.getVersion());
        return event;
    }

    private void requireOrderNo(String orderNo) {
        if (!StringUtils.hasText(orderNo)) {
            throw new IllegalArgumentException("orderNo must not be blank");
        }
    }

    /**
     * 订单事件分页查询（后台按订单号或事件类型筛选）。
     */
    public Page<OcOrderEvent> pageEvents(int page, int size, String orderNo, String eventType) {
        LambdaQueryWrapper<OcOrderEvent> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(StringUtils.hasText(orderNo), OcOrderEvent::getOrderNo, orderNo)
                .eq(StringUtils.hasText(eventType), OcOrderEvent::getEventType, eventType)
                .orderByDesc(OcOrderEvent::getCreatedAt);
        return page(new Page<>(page, size), wrapper);
    }
}
