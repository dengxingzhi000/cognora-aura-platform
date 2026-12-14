package com.cognora.ecom.live.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.cognora.ecom.live.domain.entity.LiveProduct;
import com.cognora.ecom.live.service.ILiveProductService;
import com.cognora.platform.common.log.annotation.AuditLog;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RequiredArgsConstructor
@Slf4j
@RestController
@RequestMapping("/api/v1/live")
@Tag(name = "直播商品链接", description = "直播间小黄车商品的上下架、排序、讲解与点击统计。")
public class LiveProductController {

    private final ILiveProductService productService;

    @Operation(summary = "分页查询直播商品", description = "管理端按直播间与状态分页查询商品链接。")
    @GetMapping("/rooms/{roomId}/products/page")
    @PreAuthorize("hasAuthority('live:product:page')")
    public Page<LiveProduct> page(@Parameter(description = "直播间 ID") @PathVariable Long roomId,
                                  @Parameter(description = "页码") @RequestParam(defaultValue = "1") int page,
                                  @Parameter(description = "每页数量") @RequestParam(defaultValue = "20") int size,
                                  @Parameter(description = "状态：ON_SHELF/OFF_SHELF") @RequestParam(required = false) String status) {
        return productService.pageQuery(page, size, roomId, status);
    }

    @Operation(summary = "上商品链接", description = "把商品以快照形式加入直播间小黄车。")
    @PostMapping("/rooms/{roomId}/products")
    @PreAuthorize("hasAuthority('live:product:create')")
    @AuditLog(operation = "直播间上商品链接", businessType = "LIVE", riskLevel = 3)
    public LiveProduct create(@Parameter(description = "直播间 ID") @PathVariable Long roomId,
                              @RequestBody LiveProduct link) {
        log.info("[API] Link live product: roomId={}, productId={}", roomId, link.getProductId());
        return productService.addProduct(roomId, link);
    }

    @Operation(summary = "更新直播商品", description = "更新商品快照、库存、排序与上下架状态。")
    @PutMapping("/live-products/{id}")
    @PreAuthorize("hasAuthority('live:product:update')")
    @AuditLog(operation = "更新直播商品链接", businessType = "LIVE", riskLevel = 2)
    public LiveProduct update(@Parameter(description = "商品链接 ID") @PathVariable Long id,
                              @RequestBody LiveProduct patch) {
        log.info("[API] Update live product link: id={}", id);
        return productService.updateProduct(id, patch);
    }

    @Operation(summary = "设置/取消讲解", description = "同一时刻一个直播间只有一个商品处于讲解中。")
    @PostMapping("/live-products/{id}/pin")
    @PreAuthorize("hasAuthority('live:product:pin')")
    @AuditLog(operation = "切换直播商品讲解状态", businessType = "LIVE", riskLevel = 2)
    public LiveProduct pin(@Parameter(description = "商品链接 ID") @PathVariable Long id,
                           @Parameter(description = "true-讲解中，false-取消讲解") @RequestParam(defaultValue = "true") boolean pinned) {
        log.info("[API] Pin live product: id={}, pinned={}", id, pinned);
        return productService.pin(id, pinned);
    }

    @Operation(summary = "移除商品链接", description = "从直播间小黄车移除商品链接。")
    @DeleteMapping("/live-products/{id}")
    @PreAuthorize("hasAuthority('live:product:delete')")
    @AuditLog(operation = "移除直播商品链接", businessType = "LIVE", riskLevel = 3)
    public boolean delete(@Parameter(description = "商品链接 ID") @PathVariable Long id) {
        log.info("[API] Unlink live product: id={}", id);
        productService.removeProduct(id);
        return true;
    }

    @Operation(summary = "记录商品点击", description = "买家点击小黄车商品时累加点击次数。")
    @PostMapping("/live-products/{id}/click")
    public LiveProduct click(@Parameter(description = "商品链接 ID") @PathVariable Long id) {
        return productService.click(id);
    }
}
