package com.cognora.ecom.promotion.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.cognora.ecom.promotion.domain.entity.TieredPricing;
import com.cognora.ecom.promotion.service.ITieredPricingService;
import com.cognora.platform.common.log.annotation.AuditLog;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@RequiredArgsConstructor
@Slf4j
@RestController
@RequestMapping("/api/v1/promotions/tiered-pricing")
@Tag(name = "阶梯价", description = "按购买数量区间的阶梯单价/折扣维护与试算接口。")
public class TieredPricingController {

    private final ITieredPricingService pricingService;

    @Operation(summary = "分页查询阶梯价", description = "按活动与商品分页查询阶梯价配置。")
    @GetMapping("/page")
    public Page<TieredPricing> page(@RequestParam(defaultValue = "1") int page,
                                    @RequestParam(defaultValue = "20") int size,
                                    @Parameter(description = "活动 ID") @RequestParam(required = false) Long activityId,
                                    @Parameter(description = "商品 ID") @RequestParam(required = false) Long productId) {
        return pricingService.pageQuery(page, size, activityId, productId);
    }

    @Operation(summary = "按商品查询阶梯价", description = "列出指定商品的全部阶梯档位，按起订量升序。")
    @GetMapping("/product/{productId}")
    public List<TieredPricing> listByProduct(@Parameter(description = "商品 ID") @PathVariable Long productId) {
        return pricingService.listByProduct(productId);
    }

    @Operation(summary = "新建阶梯价", description = "新增一个数量区间的阶梯价配置。")
    @PostMapping
    @AuditLog(operation = "新建阶梯价", businessType = "PROMOTION", riskLevel = 3)
    public TieredPricing create(@RequestBody TieredPricing pricing) {
        log.info("[API] Create tiered pricing: productId={}", pricing.getProductId());
        return pricingService.create(pricing);
    }

    @Operation(summary = "更新阶梯价", description = "更新档位的数量区间、单价或折扣率；未提供的字段保持原值。")
    @PutMapping("/{id}")
    @AuditLog(operation = "更新阶梯价", businessType = "PROMOTION", riskLevel = 3)
    public TieredPricing update(@Parameter(description = "阶梯价 ID") @PathVariable Long id,
                                @RequestBody TieredPricing patch) {
        return pricingService.updatePricing(id, patch);
    }

    @Operation(summary = "删除阶梯价", description = "删除指定阶梯价配置。")
    @DeleteMapping("/{id}")
    @AuditLog(operation = "删除阶梯价", businessType = "PROMOTION", riskLevel = 3)
    public boolean delete(@Parameter(description = "阶梯价 ID") @PathVariable Long id) {
        pricingService.removePricing(id);
        return true;
    }

    @Operation(summary = "阶梯价试算", description = "按商品与购买数量试算命中档位与单价；未命中返回兜底单价。")
    @GetMapping("/quote")
    public Map<String, Object> quote(@Parameter(description = "商品 ID") @RequestParam Long productId,
                                     @Parameter(description = "购买数量") @RequestParam int quantity,
                                     @Parameter(description = "兜底单价") @RequestParam(required = false) BigDecimal fallbackPrice) {
        TieredPricing matched = pricingService.resolve(productId, quantity);
        BigDecimal unitPrice = pricingService.priceFor(productId, quantity, fallbackPrice);
        return Map.of(
                "productId", productId,
                "quantity", quantity,
                "matchedTierId", matched == null ? "" : matched.getId(),
                "unitPrice", unitPrice == null ? "" : unitPrice);
    }
}
