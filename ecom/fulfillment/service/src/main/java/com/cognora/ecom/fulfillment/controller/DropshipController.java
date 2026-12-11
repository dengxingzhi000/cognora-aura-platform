package com.cognora.ecom.fulfillment.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.cognora.ecom.fulfillment.domain.entity.DropshipConfig;
import com.cognora.ecom.fulfillment.domain.entity.DropshipOrder;
import com.cognora.ecom.fulfillment.service.IDropshipService;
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
@RequestMapping("/api/v1/fulfillments/dropship")
@Tag(name = "代销直发", description = "供应商直发的商品配置与委托单接口。")
public class DropshipController {

    private final IDropshipService dropshipService;

    @Operation(summary = "分页查询代销配置", description = "按供应商、商品与状态分页查询代销直发配置。")
    @GetMapping("/configs/page")
    @PreAuthorize("hasAuthority('fulfillment:dropship:page-configs')")
    public Page<DropshipConfig> pageConfigs(@RequestParam(defaultValue = "1") int page,
                                            @RequestParam(defaultValue = "20") int size,
                                            @Parameter(description = "供应商 ID") @RequestParam(required = false) Long supplierId,
                                            @Parameter(description = "商品 ID") @RequestParam(required = false) Long productId,
                                            @Parameter(description = "状态：1-启用，0-停用") @RequestParam(required = false) Integer status) {
        return dropshipService.pageConfigs(page, size, supplierId, productId, status);
    }

    @Operation(summary = "新建代销配置", description = "登记供应商直发商品的起订量、时效与发货方式。")
    @PostMapping("/configs")
    @PreAuthorize("hasAuthority('fulfillment:dropship:create-config')")
    @AuditLog(operation = "新建代销直发配置", businessType = "FULFILLMENT", riskLevel = 3)
    public DropshipConfig createConfig(@RequestBody DropshipConfig config) {
        log.info("[API] Create dropship config: supplierId={}, productId={}",
                config.getSupplierId(), config.getProductId());
        return dropshipService.createConfig(config);
    }

    @Operation(summary = "更新代销配置", description = "更新代销直发配置的时效、起订量与状态。")
    @PutMapping("/configs/{id}")
    @PreAuthorize("hasAuthority('fulfillment:dropship:update-config')")
    @AuditLog(operation = "更新代销直发配置", businessType = "FULFILLMENT", riskLevel = 3)
    public DropshipConfig updateConfig(@Parameter(description = "配置 ID") @PathVariable Long id,
                                       @RequestBody DropshipConfig patch) {
        return dropshipService.updateConfig(id, patch);
    }

    @Operation(summary = "删除代销配置", description = "删除指定代销直发配置。")
    @DeleteMapping("/configs/{id}")
    @PreAuthorize("hasAuthority('fulfillment:dropship:delete-config')")
    @AuditLog(operation = "删除代销直发配置", businessType = "FULFILLMENT", riskLevel = 3)
    public boolean removeConfig(@Parameter(description = "配置 ID") @PathVariable Long id) {
        dropshipService.removeConfig(id);
        return true;
    }

    @Operation(summary = "分页查询代销委托单", description = "按履约单号与状态分页查询代销委托单。")
    @GetMapping("/orders/page")
    @PreAuthorize("hasAuthority('fulfillment:dropship:page-orders')")
    public Page<DropshipOrder> pageOrders(@RequestParam(defaultValue = "1") int page,
                                          @RequestParam(defaultValue = "20") int size,
                                          @Parameter(description = "履约单号") @RequestParam(required = false) String fulfillmentNo,
                                          @Parameter(description = "状态") @RequestParam(required = false) Integer status) {
        return dropshipService.pageOrders(page, size, fulfillmentNo, status);
    }

    @Operation(summary = "登记代销委托单", description = "为履约单登记供应商直发委托单；同履约单同供应商幂等返回。")
    @PostMapping("/orders")
    @PreAuthorize("hasAuthority('fulfillment:dropship:create-order')")
    @AuditLog(operation = "登记代销委托单", businessType = "FULFILLMENT", riskLevel = 3)
    public DropshipOrder createOrder(@RequestBody DropshipOrder order) {
        log.info("[API] Create dropship order: fulfillmentNo={}", order.getFulfillmentNo());
        return dropshipService.createOrder(order);
    }

    @Operation(summary = "更新代销委托单", description = "回填供应商单号或推进委托单状态；未提供的字段保持原值。")
    @PutMapping("/orders/{id}")
    @PreAuthorize("hasAuthority('fulfillment:dropship:update-order')")
    @AuditLog(operation = "更新代销委托单", businessType = "FULFILLMENT", riskLevel = 3)
    public DropshipOrder updateOrder(@Parameter(description = "委托单 ID") @PathVariable Long id,
                                     @RequestBody DropshipOrder patch) {
        log.info("[API] Update dropship order: id={}", id);
        return dropshipService.updateOrder(id, patch);
    }

    @Operation(summary = "删除代销委托单", description = "删除指定代销委托单。")
    @DeleteMapping("/orders/{id}")
    @PreAuthorize("hasAuthority('fulfillment:dropship:delete-order')")
    @AuditLog(operation = "删除代销委托单", businessType = "FULFILLMENT", riskLevel = 4)
    public boolean removeOrder(@Parameter(description = "委托单 ID") @PathVariable Long id) {
        dropshipService.removeOrder(id);
        return true;
    }
}
