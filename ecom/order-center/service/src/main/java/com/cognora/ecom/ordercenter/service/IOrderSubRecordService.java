package com.cognora.ecom.ordercenter.service;

import com.cognora.ecom.ordercenter.domain.entity.OcOrderEvent;
import com.cognora.ecom.ordercenter.domain.entity.OcOrderLogistics;
import com.cognora.ecom.ordercenter.domain.entity.OcOrderPayment;
import com.cognora.ecom.ordercenter.domain.entity.OcOrderStateHistory;

import java.util.List;

/**
 * 订单子记录：支付、物流、状态历史与事件。写操作均为追加，读按订单号聚合。
 */
public interface IOrderSubRecordService {

    List<OcOrderPayment> listPayments(String orderNo);

    OcOrderPayment recordPayment(OcOrderPayment payment);

    List<OcOrderLogistics> listLogistics(String orderNo);

    OcOrderLogistics recordLogistics(OcOrderLogistics logistics);

    List<OcOrderStateHistory> listStateHistory(String orderNo);

    OcOrderStateHistory appendStateChange(String orderNo, String fromState, String toState,
                                          String operator, String reason);

    List<OcOrderEvent> listEvents(String orderNo);

    /**
     * 事件追加：eventId 幂等（重复 eventId 直接返回已有事件），version 自动顺延。
     */
    OcOrderEvent appendEvent(String orderNo, String eventId, String eventType, java.util.Map<String, Object> data);

    /**
     * 后台按订单号/事件类型分页查询订单事件。
     */
    com.baomidou.mybatisplus.extension.plugins.pagination.Page<OcOrderEvent> pageEvents(
            int page, int size, String orderNo, String eventType);
}
