package com.cognora.ecom.fulfillment.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.cognora.ecom.fulfillment.domain.entity.ThreePlConfig;
import com.cognora.ecom.fulfillment.domain.entity.ThreePlOrder;
import com.cognora.ecom.fulfillment.service.IThreePlService;
import com.cognora.platform.common.log.annotation.AuditLog;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RequiredArgsConstructor
@Slf4j
@RestController
@RequestMapping("/api/v1/fulfillments/3pl")
@Tag(name = "三方物流(3PL)", description = "3PL 服务商配置与委托单的维护接口；密钥不回显。")
public class ThreePlController {

    private final IThreePlService threePlService;

    @Operation(summary = "分页查询 3PL 配置", description = "按服务商名称与状态分页查询 3PL 配置。")
    @GetMapping("/configs/page")
    @PreAuthorize("hasAuthority('fulfillment:3pl:page-configs')")
    public Page<ThreePlConfig> pageConfigs(@RequestParam(defaultValue = "1") int page,
                                           @RequestParam(defaultValue = "20") int size,
                                           @Parameter(description = "服务商名称关键字") @RequestParam(required = false) String providerName,
                                           @Parameter(description = "状态：1-启用，0-停用") @RequestParam(required = false) Integer status) {
        return threePlService.pageConfigs(page, size, providerName, status);
    }

    @Operation(summary = "新建 3PL 配置", description = "登记 3PL 服务商的接口地址、凭据与可承接的服务类型。")
    @PostMapping("/configs")
    @PreAuthorize("hasAuthority('fulfillment:3pl:create-config')")
    @AuditLog(operation = "新建3PL服务商配置", businessType = "FULFILLMENT", riskLevel = 4)
    public ThreePlConfig createConfig(@RequestBody ThreePlConfig config) {
        log.info("[API] Create 3PL config: provider={}", config.getProviderName());
        return threePlService.createConfig(config);
    }

    @Operation(summary = "更新 3PL 配置", description = "更新 3PL 配置；未提供的密钥字段保持原值。")
    @PutMapping("/configs/{id}")
    @PreAuthorize("hasAuthority('fulfillment:3pl:update-config')")
    @AuditLog(operation = "更新3PL服务商配置", businessType = "FULFILLMENT", riskLevel = 4)
    public ThreePlConfig updateConfig(@Parameter(description = "配置 ID") @PathVariable Long id,
                                      @RequestBody ThreePlConfig patch) {
        return threePlService.updateConfig(id, patch);
    }

    @Operation(summary = "删除 3PL 配置", description = "删除指定 3PL 服务商配置。")
    @DeleteMapping("/configs/{id}")
    @PreAuthorize("hasAuthority('fulfillment:3pl:delete-config')")
    @AuditLog(operation = "删除3PL服务商配置", businessType = "FULFILLMENT", riskLevel = 4)
    public boolean removeConfig(@Parameter(description = "配置 ID") @PathVariable Long id) {
        threePlService.removeConfig(id);
        return true;
    }

    @Operation(summary = "分页查询 3PL 委托单", description = "按履约单号与状态分页查询 3PL 委托单。")
    @GetMapping("/orders/page")
    @PreAuthorize("hasAuthority('fulfillment:3pl:page-orders')")
    public Page<ThreePlOrder> pageOrders(@RequestParam(defaultValue = "1") int page,
                                         @RequestParam(defaultValue = "20") int size,
                                         @Parameter(description = "履约单号") @RequestParam(required = false) String fulfillmentNo,
                                         @Parameter(description = "状态") @RequestParam(required = false) Integer status) {
        return threePlService.pageOrders(page, size, fulfillmentNo, status);
    }

    @Operation(summary = "登记 3PL 委托单", description = "为履约单登记 3PL 委托单；同履约单同服务商幂等返回。")
    @PostMapping("/orders")
    @PreAuthorize("hasAuthority('fulfillment:3pl:create-order')")
    @AuditLog(operation = "登记3PL委托单", businessType = "FULFILLMENT", riskLevel = 3)
    public ThreePlOrder createOrder(@RequestBody ThreePlOrder order) {
        log.info("[API] Create 3PL order: fulfillmentNo={}", order.getFulfillmentNo());
        return threePlService.createOrder(order);
    }

    @Operation(summary = "更新 3PL 委托单", description = "回填服务商单号、实际费用或推进委托单状态；未提供的字段保持原值。")
    @PutMapping("/orders/{id}")
    @PreAuthorize("hasAuthority('fulfillment:3pl:update-order')")
    @AuditLog(operation = "更新3PL委托单", businessType = "FULFILLMENT", riskLevel = 3)
    public ThreePlOrder updateOrder(@Parameter(description = "委托单 ID") @PathVariable Long id,
                                    @RequestBody ThreePlOrder patch) {
        log.info("[API] Update 3PL order: id={}", id);
        return threePlService.updateOrder(id, patch);
    }

    @Operation(summary = "删除 3PL 委托单", description = "删除指定 3PL 委托单。")
    @DeleteMapping("/orders/{id}")
    @PreAuthorize("hasAuthority('fulfillment:3pl:delete-order')")
    @AuditLog(operation = "删除3PL委托单", businessType = "FULFILLMENT", riskLevel = 4)
    public boolean removeOrder(@Parameter(description = "委托单 ID") @PathVariable Long id) {
        threePlService.removeOrder(id);
        return true;
    }
}
