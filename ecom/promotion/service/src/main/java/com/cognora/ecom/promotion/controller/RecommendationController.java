package com.cognora.ecom.promotion.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.cognora.ecom.promotion.domain.entity.RecommendationLog;
import com.cognora.ecom.promotion.service.IRecommendationService;
import com.cognora.platform.common.web.ownership.OwnershipGuard;
import com.cognora.platform.common.web.util.SecurityUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;

@RequiredArgsConstructor
@Slf4j
@RestController
@RequestMapping("/api/v1/promotions/recommendations")
@Tag(name = "推荐日志", description = "推荐曝光上报、点击回填与热门召回接口。")
public class RecommendationController {

    private final IRecommendationService recommendationService;

    @Operation(summary = "分页查询推荐日志", description = "按用户、商品与点击状态分页查询推荐曝光记录。")
    @GetMapping("/page")
    public Page<RecommendationLog> page(@RequestParam(defaultValue = "1") int page,
                                        @RequestParam(defaultValue = "20") int size,
                                        @Parameter(description = "用户标识") @RequestParam(required = false) String userId,
                                        @Parameter(description = "商品 ID") @RequestParam(required = false) Long productId,
                                        @Parameter(description = "是否点击") @RequestParam(required = false) Boolean clicked) {
        return recommendationService.pageQuery(page, size, userId, productId, clicked);
    }

    @Operation(summary = "上报推荐曝光", description = "记录当前登录用户的一次推荐曝光，用于效果分析。")
    @PostMapping
    public RecommendationLog log(@RequestBody LogRequest request) {
        String currentUserId = SecurityUtils.requireCurrentUserUuid().toString();
        log.info("[API] Log recommendation: productId={}", request.getProductId());
        return recommendationService.log(currentUserId, request.getProductId(),
                request.getRecommendationType(), request.getScore(), request.getPosition());
    }

    @Operation(summary = "回填点击", description = "将指定推荐曝光记录标记为已点击。")
    @PostMapping("/{logId}/click")
    public boolean markClicked(@Parameter(description = "推荐日志 ID") @PathVariable Long logId) {
        recommendationService.markClicked(logId);
        return true;
    }

    @Operation(summary = "热门召回", description = "按当前登录用户最近的曝光去重取前 N 个商品。")
    @GetMapping("/top")
    public List<Long> top(@Parameter(description = "用户标识（以登录态为准）") @RequestParam(required = false) String userId,
                          @RequestParam(defaultValue = "10") int limit) {
        String current = SecurityUtils.requireCurrentUserUuid().toString();
        if (userId != null && !userId.isBlank()) {
            OwnershipGuard.requireSelfOrThrow(userId);
        }
        return recommendationService.topProductIds(current, limit);
    }

    @Data
    public static class LogRequest {
        private Long productId;
        private String recommendationType;
        private BigDecimal score;
        private Integer position;
    }
}
