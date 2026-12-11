package com.cognora.ecom.mall.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.cognora.ecom.mall.domain.entity.SellerShop;
import com.cognora.ecom.mall.service.ISellerShopService;
import com.cognora.platform.common.log.annotation.AuditLog;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RequiredArgsConstructor
@Slf4j
@RestController
@RequestMapping("/api/v1/mall/shops")
@Tag(name = "卖家店铺", description = "卖家店铺的登记、分页查询、更新与停用接口。")
public class SellerShopController {

    private final ISellerShopService shopService;

    @Operation(summary = "分页查询店铺", description = "按卖家、状态与店铺名称关键字分页查询店铺。")
    @GetMapping("/page")
    @PreAuthorize("hasAuthority('mall:shop:page')")
    public Page<SellerShop> page(@RequestParam(defaultValue = "1") int page,
                                 @RequestParam(defaultValue = "20") int size,
                                 @Parameter(description = "卖家 ID") @RequestParam(required = false) Long sellerId,
                                 @Parameter(description = "状态：1-营业，0-停用") @RequestParam(required = false) Integer status,
                                 @Parameter(description = "店铺名称关键字") @RequestParam(required = false) String keyword) {
        return shopService.pageQuery(page, size, sellerId, status, keyword);
    }

    @Operation(summary = "按卖家查询店铺", description = "列出指定卖家名下的全部店铺。")
    @GetMapping("/seller/{sellerId}")
    @PreAuthorize("hasAuthority('mall:shop:list-by-seller')")
    public List<SellerShop> listBySeller(@Parameter(description = "卖家 ID") @PathVariable Long sellerId) {
        return shopService.listBySeller(sellerId);
    }

    @Operation(summary = "查询店铺详情", description = "按店铺 ID 获取店铺档案。")
    @GetMapping("/detail/{id}")
    @PreAuthorize("hasAuthority('mall:shop:view')")
    public SellerShop get(@Parameter(description = "店铺 ID") @PathVariable Long id) {
        return shopService.getById(id);
    }

    @Operation(summary = "新建店铺", description = "为卖家登记新店铺。")
    @PostMapping
    @PreAuthorize("hasAuthority('mall:shop:create')")
    @AuditLog(operation = "新建卖家店铺", businessType = "MALL", riskLevel = 3)
    public SellerShop create(@RequestBody SellerShop shop) {
        log.info("[API] Create shop: sellerId={}", shop.getSellerId());
        return shopService.createShop(shop);
    }

    @Operation(summary = "更新店铺", description = "更新店铺名称、Logo、简介、经营类目与状态。")
    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('mall:shop:update')")
    @AuditLog(operation = "更新卖家店铺", businessType = "MALL", riskLevel = 2)
    public SellerShop update(@Parameter(description = "店铺 ID") @PathVariable Long id,
                             @RequestBody SellerShop patch) {
        log.info("[API] Update shop: id={}", id);
        return shopService.updateShop(id, patch);
    }

    @Operation(summary = "删除店铺", description = "删除指定店铺档案。")
    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('mall:shop:delete')")
    @AuditLog(operation = "删除卖家店铺", businessType = "MALL", riskLevel = 4)
    public boolean delete(@Parameter(description = "店铺 ID") @PathVariable Long id) {
        log.info("[API] Delete shop: id={}", id);
        shopService.removeShop(id);
        return true;
    }
}
