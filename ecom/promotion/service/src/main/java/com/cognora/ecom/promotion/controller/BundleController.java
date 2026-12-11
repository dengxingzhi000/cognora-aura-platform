package com.cognora.ecom.promotion.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.cognora.ecom.promotion.domain.entity.Bundle;
import com.cognora.ecom.promotion.domain.entity.BundleItem;
import com.cognora.ecom.promotion.service.IBundleService;
import com.cognora.platform.common.log.annotation.AuditLog;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RequiredArgsConstructor
@Slf4j
@RestController
@RequestMapping("/api/v1/promotions/bundles")
@Tag(name = "组合套餐", description = "套餐及其明细的维护与查询接口。")
public class BundleController {

    private final IBundleService bundleService;

    @Operation(summary = "分页查询套餐", description = "按状态与套餐名称关键字分页查询套餐。")
    @GetMapping("/page")
    public Page<Bundle> page(@RequestParam(defaultValue = "1") int page,
                             @RequestParam(defaultValue = "20") int size,
                             @Parameter(description = "状态：1-生效，0-停用") @RequestParam(required = false) Integer status,
                             @Parameter(description = "套餐名称关键字") @RequestParam(required = false) String keyword) {
        return bundleService.pageQuery(page, size, status, keyword);
    }

    @Operation(summary = "查询套餐明细", description = "列出指定套餐包含的商品明细。")
    @GetMapping("/{id}/items")
    public List<BundleItem> items(@Parameter(description = "套餐 ID") @PathVariable Long id) {
        return bundleService.listItems(id);
    }

    @Operation(summary = "新建套餐", description = "新建套餐并整体写入明细。")
    @PostMapping
    @AuditLog(operation = "新建组合套餐", businessType = "PROMOTION", riskLevel = 3)
    public Bundle create(@RequestBody CreateBundleRequest request) {
        log.info("[API] Create bundle: name={}", request.getBundle() == null ? null : request.getBundle().getBundleName());
        return bundleService.createBundle(request.getBundle(), request.getItems());
    }

    @Operation(summary = "更新套餐", description = "更新套餐名称、类型、折扣与状态。")
    @PutMapping("/{id}")
    @AuditLog(operation = "更新组合套餐", businessType = "PROMOTION", riskLevel = 2)
    public Bundle update(@Parameter(description = "套餐 ID") @PathVariable Long id,
                         @RequestBody Bundle patch) {
        return bundleService.updateBundle(id, patch);
    }

    @Operation(summary = "覆盖套餐明细", description = "以请求体整体替换套餐明细。")
    @PutMapping("/{id}/items")
    @AuditLog(operation = "覆盖套餐明细", businessType = "PROMOTION", riskLevel = 3)
    public List<BundleItem> replaceItems(@Parameter(description = "套餐 ID") @PathVariable Long id,
                                         @RequestBody List<BundleItem> items) {
        return bundleService.replaceItems(id, items);
    }

    @Operation(summary = "删除套餐", description = "删除套餐及其明细。")
    @DeleteMapping("/{id}")
    @AuditLog(operation = "删除组合套餐", businessType = "PROMOTION", riskLevel = 4)
    public boolean delete(@Parameter(description = "套餐 ID") @PathVariable Long id) {
        bundleService.removeBundle(id);
        return true;
    }

    @Data
    public static class CreateBundleRequest {
        private Bundle bundle;
        private List<BundleItem> items;
    }
}
