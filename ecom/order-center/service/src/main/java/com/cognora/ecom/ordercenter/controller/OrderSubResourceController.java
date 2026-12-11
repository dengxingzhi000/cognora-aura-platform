package com.cognora.ecom.ordercenter.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.cognora.ecom.ordercenter.domain.entity.OcOrderEvent;
import com.cognora.ecom.ordercenter.domain.entity.OcOrderLogistics;
import com.cognora.ecom.ordercenter.domain.entity.OcOrderPayment;
import com.cognora.ecom.ordercenter.domain.entity.OcOrderSplit;
import com.cognora.ecom.ordercenter.domain.entity.OcOrderStateHistory;
import com.cognora.ecom.ordercenter.service.IOrderSplitService;
import com.cognora.ecom.ordercenter.service.IOrderSubRecordService;
import com.cognora.platform.common.log.annotation.AuditLog;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * 订单子资源：支付记录、物流、状态流转、事件与拆单。
 *
 * <p>与 {@link OrderCenterController} 的订单主流程端点分开，便于权限与审计粒度区分。</p>
 */
@RequiredArgsConstructor
@Slf4j
@RestController
@RequestMapping("/api/v1/orders")
@Tag(name = "订单中心-子资源", description = "订单支付记录、物流、状态流转、事件溯源与拆单关系接口。")
public class OrderSubResourceController {

    private final IOrderSubRecordService subRecordService;
    private final IOrderSplitService splitService;

    // ── 支付记录 ──────────────────────────────────────────────────────────

    @Operation(summary = "查询订单支付记录", description = "列出订单关联的支付流水。")
    @GetMapping("/{orderNo}/payments")
    @PreAuthorize("hasAuthority('order-center:payment:list')")
    public List<OcOrderPayment> listPayments(@Parameter(description = "订单号") @PathVariable String orderNo) {
        return subRecordService.listPayments(orderNo);
    }

    @Operation(summary = "登记订单支付记录", description = "为订单追加一条支付流水，用于与支付中心对账。")
    @PostMapping("/{orderNo}/payments")
    @PreAuthorize("hasAuthority('order-center:payment:record')")
    @AuditLog(operation = "登记订单支付记录", businessType = "ORDER_CENTER", riskLevel = 3)
    public OcOrderPayment recordPayment(@Parameter(description = "订单号") @PathVariable String orderNo,
                                        @RequestBody OcOrderPayment payment) {
        payment.setOrderNo(orderNo);
        return subRecordService.recordPayment(payment);
    }

    // ── 物流 ──────────────────────────────────────────────────────────────

    @Operation(summary = "查询订单物流", description = "列出订单的全部运单记录。")
    @GetMapping("/{orderNo}/logistics")
    @PreAuthorize("hasAuthority('order-center:logistics:list')")
    public List<OcOrderLogistics> listLogistics(@Parameter(description = "订单号") @PathVariable String orderNo) {
        return subRecordService.listLogistics(orderNo);
    }

    @Operation(summary = "登记订单物流", description = "为订单追加一段运单记录。")
    @PostMapping("/{orderNo}/logistics")
    @PreAuthorize("hasAuthority('order-center:logistics:record')")
    @AuditLog(operation = "登记订单物流", businessType = "ORDER_CENTER", riskLevel = 3)
    public OcOrderLogistics recordLogistics(@Parameter(description = "订单号") @PathVariable String orderNo,
                                            @RequestBody OcOrderLogistics logistics) {
        logistics.setOrderNo(orderNo);
        return subRecordService.recordLogistics(logistics);
    }

    // ── 状态历史 ──────────────────────────────────────────────────────────

    @Operation(summary = "查询状态流转", description = "按时间升序列出订单状态迁移历史。")
    @GetMapping("/{orderNo}/history")
    @PreAuthorize("hasAuthority('order-center:history:list')")
    public List<OcOrderStateHistory> listHistory(@Parameter(description = "订单号") @PathVariable String orderNo) {
        return subRecordService.listStateHistory(orderNo);
    }

    @Operation(summary = "追加状态流转", description = "记录一次订单状态迁移（from → to）。")
    @PostMapping("/{orderNo}/history")
    @PreAuthorize("hasAuthority('order-center:history:append')")
    @AuditLog(operation = "追加订单状态流转", businessType = "ORDER_CENTER", riskLevel = 2)
    public OcOrderStateHistory appendHistory(@Parameter(description = "订单号") @PathVariable String orderNo,
                                             @RequestBody StateChangeRequest request) {
        log.info("[API] Append order state: orderNo={}, to={}", orderNo, request.getToState());
        return subRecordService.appendStateChange(orderNo, request.getFromState(), request.getToState(),
                request.getOperator(), request.getReason());
    }

    // ── 事件 ──────────────────────────────────────────────────────────────

    @Operation(summary = "查询订单事件", description = "按版本升序列出订单事件。")
    @GetMapping("/{orderNo}/events")
    @PreAuthorize("hasAuthority('order-center:event:list')")
    public List<OcOrderEvent> listEvents(@Parameter(description = "订单号") @PathVariable String orderNo) {
        return subRecordService.listEvents(orderNo);
    }

    @Operation(summary = "分页查询订单事件", description = "按订单号与事件类型分页查询全部订单事件。")
    @GetMapping("/events/page")
    @PreAuthorize("hasAuthority('order-center:event:page')")
    public Page<OcOrderEvent> pageEvents(@RequestParam(defaultValue = "1") int page,
                                         @RequestParam(defaultValue = "20") int size,
                                         @Parameter(description = "订单号") @RequestParam(required = false) String orderNo,
                                         @Parameter(description = "事件类型") @RequestParam(required = false) String eventType) {
        return subRecordService.pageEvents(page, size, orderNo, eventType);
    }

    @Operation(summary = "追加订单事件", description = "追加订单事件；同一 eventId 幂等返回已有事件。")
    @PostMapping("/{orderNo}/events")
    @PreAuthorize("hasAuthority('order-center:event:append')")
    @AuditLog(operation = "追加订单事件", businessType = "ORDER_CENTER", riskLevel = 2)
    public OcOrderEvent appendEvent(@Parameter(description = "订单号") @PathVariable String orderNo,
                                    @RequestBody AppendEventRequest request) {
        return subRecordService.appendEvent(orderNo, request.getEventId(), request.getEventType(),
                request.getData());
    }

    // ── 拆单 ──────────────────────────────────────────────────────────────

    @Operation(summary = "查询子单", description = "列出父单拆分出的子单。")
    @GetMapping("/{orderNo}/splits")
    @PreAuthorize("hasAuthority('order-center:split:list')")
    public List<OcOrderSplit> listSplits(@Parameter(description = "父订单号") @PathVariable String orderNo) {
        return splitService.listByParent(orderNo);
    }

    @Operation(summary = "分页查询拆单", description = "按父单号与拆单类型分页查询拆单关系。")
    @GetMapping("/splits/page")
    @PreAuthorize("hasAuthority('order-center:split:page')")
    public Page<OcOrderSplit> pageSplits(@RequestParam(defaultValue = "1") int page,
                                         @RequestParam(defaultValue = "20") int size,
                                         @Parameter(description = "父订单号") @RequestParam(required = false) String parentOrderNo,
                                         @Parameter(description = "拆单类型") @RequestParam(required = false) String splitType) {
        return splitService.pageQuery(page, size, parentOrderNo, splitType);
    }

    @Operation(summary = "登记拆单", description = "记录父单与子单的拆分关系。")
    @PostMapping("/{orderNo}/splits")
    @PreAuthorize("hasAuthority('order-center:split:create')")
    @AuditLog(operation = "登记订单拆单", businessType = "ORDER_CENTER", riskLevel = 3)
    public OcOrderSplit createSplit(@Parameter(description = "父订单号") @PathVariable String orderNo,
                                    @RequestBody CreateSplitRequest request) {
        log.info("[API] Create order split: parent={}, child={}", orderNo, request.getChildOrderNo());
        return splitService.createSplit(orderNo, request.getChildOrderNo(), request.getSplitType(),
                request.getSplitReason());
    }

    @Data
    public static class StateChangeRequest {
        private String fromState;
        private String toState;
        private String operator;
        private String reason;
    }

    @Data
    public static class AppendEventRequest {
        private String eventId;
        private String eventType;
        private Map<String, Object> data;
    }

    @Data
    public static class CreateSplitRequest {
        private String childOrderNo;
        private String splitType;
        private String splitReason;
    }
}
