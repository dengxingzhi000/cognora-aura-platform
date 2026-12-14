package com.cognora.ecom.promotion.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.cognora.ecom.promotion.domain.entity.FlashSale;
import com.cognora.ecom.promotion.service.IFlashSaleService;
import com.cognora.platform.common.log.annotation.AuditLog;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 秒杀活动：{@code /active}、{@code /check-stock}、{@code /purchase} 是买家自助接口，
 * 其余分页/维护端点供后台配置秒杀场次。整段前缀在网关豁免清单内，管理端点按既有口径
 * 只挂 {@code @AuditLog}、不挂 {@code @PreAuthorize}。
 */
@RequiredArgsConstructor
@Slf4j
@RestController
@RequestMapping("/api/v1/promotions/flash-sales")
@Tag(name = "秒杀活动", description = "秒杀场次维护、进行中查询、库存校验与下单扣减库存接口。")
public class FlashSaleController {

    private final IFlashSaleService flashSaleService;

    @Operation(summary = "分页查询秒杀场次", description = "按状态与商品分页查询秒杀场次，供后台维护。")
    @GetMapping("/page")
    public Page<FlashSale> page(
            @Parameter(description = "页码，默认 1") @RequestParam(defaultValue = "1") int page,
            @Parameter(description = "每页数量，默认 20") @RequestParam(defaultValue = "20") int size,
            @Parameter(description = "状态：0-停用，1-启用") @RequestParam(required = false) Integer status,
            @Parameter(description = "商品 ID") @RequestParam(required = false) Long productId) {
        return flashSaleService.pageQuery(page, size, status, productId);
    }

    @Operation(summary = "查询秒杀场次", description = "按 ID 获取秒杀场次详情。")
    @GetMapping("/{id}")
    public FlashSale get(@Parameter(description = "场次 ID") @PathVariable Long id) {
        return flashSaleService.getFlashSale(id);
    }

    @Operation(summary = "新建秒杀场次", description = "登记商品/SKU、秒杀价、库存与起止时间；新建后默认停用，需显式启动。")
    @PostMapping
    @AuditLog(operation = "新建秒杀场次", businessType = "PROMOTION", riskLevel = 3)
    public FlashSale create(@RequestBody FlashSale flashSale) {
        log.info("[API] Create flash sale: productId={}, skuId={}",
                flashSale.getProductId(), flashSale.getSkuId());
        return flashSaleService.createFlashSale(flashSale);
    }

    @Operation(summary = "更新秒杀场次", description = "更新秒杀价、库存、时间窗与状态；库存不得小于已售数量。")
    @PutMapping("/{id}")
    @AuditLog(operation = "更新秒杀场次", businessType = "PROMOTION", riskLevel = 3)
    public FlashSale update(@Parameter(description = "场次 ID") @PathVariable Long id,
                            @RequestBody FlashSale patch) {
        return flashSaleService.updateFlashSale(id, patch);
    }

    @Operation(summary = "切换秒杀场次状态", description = "启动或停用指定秒杀场次。")
    @PutMapping("/{id}/status")
    @AuditLog(operation = "切换秒杀场次状态", businessType = "PROMOTION", riskLevel = 3)
    public FlashSale updateStatus(@Parameter(description = "场次 ID") @PathVariable Long id,
                                  @Parameter(description = "目标状态：0-停用，1-启用") @RequestParam Integer status) {
        return flashSaleService.updateStatus(id, status);
    }

    @Operation(summary = "删除秒杀场次", description = "删除指定秒杀场次。")
    @DeleteMapping("/{id}")
    @AuditLog(operation = "删除秒杀场次", businessType = "PROMOTION", riskLevel = 4)
    public boolean delete(@Parameter(description = "场次 ID") @PathVariable Long id) {
        flashSaleService.removeFlashSale(id);
        return true;
    }

    @Operation(summary = "查询进行中的秒杀", description = "获取当前正在进行中的全部秒杀活动。")
    @GetMapping("/active")
    public List<FlashSale> getActiveFlashSales() {
        log.info("[API] Get active flash sales");
        return flashSaleService.getActiveFlashSales();
    }

    @Operation(summary = "校验秒杀库存", description = "判断指定秒杀活动下某 SKU 是否仍有可售库存。")
    @PostMapping("/check-stock")
    public boolean checkStock(@RequestBody CheckStockRequest request) {
        log.info("[API] Check flash sale stock: flashSaleId={}, skuId={}", request.getFlashSaleId(), request.getSkuId());
        return flashSaleService.checkStock(request.getFlashSaleId(), request.getSkuId());
    }

    @Operation(summary = "秒杀下单", description = "按指定数量扣减秒杀活动 SKU 库存并返回扣减结果。")
    @PostMapping("/purchase")
    public boolean purchase(@RequestBody PurchaseRequest request) {
        log.info("[API] Purchase flash sale: flashSaleId={}, skuId={}, quantity={}",
                request.getFlashSaleId(), request.getSkuId(), request.getQuantity());
        return flashSaleService.deductStock(request.getFlashSaleId(), request.getSkuId(), request.getQuantity());
    }

    @Data
    public static class CheckStockRequest {
        private Long flashSaleId;
        private Long skuId;
    }

    @Data
    public static class PurchaseRequest {
        private Long flashSaleId;
        private Long skuId;
        private Integer quantity;
    }
}
