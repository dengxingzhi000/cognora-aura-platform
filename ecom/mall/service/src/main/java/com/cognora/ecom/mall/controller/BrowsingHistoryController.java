package com.cognora.ecom.mall.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.cognora.ecom.mall.domain.entity.BrowsingHistory;
import com.cognora.ecom.mall.service.IBrowsingHistoryService;
import com.cognora.platform.common.web.ownership.OwnershipGuard;
import com.cognora.platform.common.web.util.SecurityUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;

@RequiredArgsConstructor
@Slf4j
@RestController
@RequestMapping("/api/v1/mall/history")
@Tag(name = "浏览足迹", description = "当前登录用户的商品浏览记录上报、分页查询与清空接口。")
public class BrowsingHistoryController {

    private final IBrowsingHistoryService historyService;

    @Operation(summary = "上报浏览记录", description = "记录当前登录用户对指定商品的一次浏览；同商品只保留最新一条。")
    @PostMapping
    public BrowsingHistory record(@RequestBody RecordRequest request,
                                  @Parameter(description = "用户标识（以登录态为准）") @RequestParam(required = false) String userId) {
        String currentUserId = currentUserId(userId);
        log.info("[API] Record browsing history: productId={}", request.getProductId());
        return historyService.record(currentUserId, request.getProductId(), request.getCategoryId());
    }

    @Operation(summary = "分页查询浏览足迹", description = "分页获取当前登录用户的浏览记录。")
    @GetMapping("/page")
    public Page<BrowsingHistory> page(@Parameter(description = "用户标识（以登录态为准）") @RequestParam(required = false) String userId,
                                      @RequestParam(defaultValue = "1") int page,
                                      @RequestParam(defaultValue = "20") int size) {
        return historyService.pageByUser(currentUserId(userId), page, size);
    }

    @Operation(summary = "清空浏览足迹", description = "清空当前登录用户的全部浏览记录。")
    @DeleteMapping
    public boolean clear(@Parameter(description = "用户标识（以登录态为准）") @RequestParam(required = false) String userId) {
        historyService.clearByUser(currentUserId(userId));
        return true;
    }

    private String currentUserId(String userId) {
        String current = SecurityUtils.requireCurrentUserUuid().toString();
        if (userId != null && !userId.isBlank()) {
            OwnershipGuard.requireSelfOrThrow(userId);
        }
        return current;
    }

    @Data
    public static class RecordRequest {
        @Parameter(description = "商品 ID")
        private Long productId;

        @Parameter(description = "商品类目 ID")
        private Long categoryId;
    }
}
