package com.cognora.ecom.mall.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.cognora.ecom.mall.domain.entity.ProductDisplay;
import com.cognora.ecom.mall.service.IProductDisplayService;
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
@RequestMapping("/api/v1/mall/product-display")
@Tag(name = "商品展示位", description = "商城前台商品展示副本的查询与维护接口。")
public class ProductDisplayController {

    private final IProductDisplayService displayService;

    @Operation(summary = "分页查询展示位", description = "按卖家、状态与标题关键字分页查询展示位。")
    @GetMapping("/page")
    @PreAuthorize("hasAuthority('mall:display:page')")
    public Page<ProductDisplay> page(@RequestParam(defaultValue = "1") int page,
                                     @RequestParam(defaultValue = "20") int size,
                                     @Parameter(description = "卖家 ID") @RequestParam(required = false) Long sellerId,
                                     @Parameter(description = "状态：1-上架，0-下架") @RequestParam(required = false) Integer status,
                                     @Parameter(description = "标题关键字") @RequestParam(required = false) String keyword) {
        return displayService.pageQuery(page, size, sellerId, status, keyword);
    }

    @Operation(summary = "按商品查询展示位", description = "按商品 ID 获取前台展示副本。")
    @GetMapping("/product/{productId}")
    public ProductDisplay getByProduct(@Parameter(description = "商品 ID") @PathVariable Long productId) {
        return displayService.getByProductId(productId);
    }

    @Operation(summary = "维护展示位", description = "按商品 ID 幂等写入展示位：已存在则更新，不存在则新建。")
    @PostMapping
    @PreAuthorize("hasAuthority('mall:display:upsert')")
    @AuditLog(operation = "维护商品展示位", businessType = "MALL", riskLevel = 2)
    public ProductDisplay upsert(@RequestBody ProductDisplay display) {
        log.info("[API] Upsert product display: productId={}", display.getProductId());
        return displayService.upsert(display);
    }

    @Operation(summary = "删除展示位", description = "删除指定商品的前台展示副本；临时下架请把状态置 0。")
    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('mall:display:delete')")
    @AuditLog(operation = "删除商品展示位", businessType = "MALL", riskLevel = 3)
    public boolean delete(@Parameter(description = "展示位 ID") @PathVariable Long id) {
        displayService.removeDisplay(id);
        return true;
    }

    @Operation(summary = "刷新评价与销量聚合", description = "手工修正展示位的评论数、评分与销量增量。")
    @PostMapping("/stats/{productId}")
    @PreAuthorize("hasAuthority('mall:display:refresh-stats')")
    @AuditLog(operation = "刷新商品展示聚合", businessType = "MALL", riskLevel = 2)
    public boolean refreshStats(@Parameter(description = "商品 ID") @PathVariable Long productId,
                                @Parameter(description = "本次评分") @RequestParam(required = false) Integer rating,
                                @Parameter(description = "评论数增量") @RequestParam(defaultValue = "0") int reviewDelta,
                                @Parameter(description = "销量增量") @RequestParam(defaultValue = "0") int salesDelta) {
        displayService.increaseReviewStats(productId, rating, reviewDelta, salesDelta);
        return true;
    }
}
