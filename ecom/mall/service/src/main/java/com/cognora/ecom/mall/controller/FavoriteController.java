package com.cognora.ecom.mall.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.cognora.ecom.mall.domain.entity.Favorite;
import com.cognora.ecom.mall.service.IFavoriteService;
import com.cognora.platform.common.web.ownership.OwnershipGuard;
import com.cognora.platform.common.web.util.SecurityUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RequiredArgsConstructor
@Slf4j
@RestController
@RequestMapping("/api/v1/mall/favorites")
@Tag(name = "商品收藏", description = "当前登录用户的收藏切换、分页与取消收藏接口。")
public class FavoriteController {

    private final IFavoriteService favoriteService;

    @Operation(summary = "分页查询收藏", description = "分页获取当前登录用户的收藏商品。")
    @GetMapping("/page")
    public Page<Favorite> page(@Parameter(description = "用户标识（以登录态为准）") @RequestParam(required = false) String userId,
                               @RequestParam(defaultValue = "1") int page,
                               @RequestParam(defaultValue = "20") int size) {
        String currentUserId = currentUserId(userId);
        return favoriteService.pageByUser(currentUserId, page, size);
    }

    @Operation(summary = "切换收藏状态", description = "收藏或取消收藏指定商品，返回切换后的状态。")
    @PostMapping("/toggle/{productId}")
    public Map<String, Object> toggle(@Parameter(description = "商品 ID") @PathVariable Long productId,
                                      @Parameter(description = "用户标识（以登录态为准）") @RequestParam(required = false) String userId) {
        String currentUserId = currentUserId(userId);
        boolean favorited = favoriteService.toggle(currentUserId, productId);
        log.info("[API] Toggle favorite: productId={}, favorited={}", productId, favorited);
        return Map.of("productId", productId, "favorited", favorited);
    }

    @Operation(summary = "取消收藏", description = "取消当前登录用户对指定商品的收藏。")
    @DeleteMapping("/{productId}")
    public boolean remove(@Parameter(description = "商品 ID") @PathVariable Long productId,
                          @Parameter(description = "用户标识（以登录态为准）") @RequestParam(required = false) String userId) {
        favoriteService.remove(currentUserId(userId), productId);
        return true;
    }

    @Operation(summary = "查询收藏状态", description = "判断当前登录用户是否已收藏指定商品。")
    @GetMapping("/{productId}/status")
    public Map<String, Object> status(@Parameter(description = "商品 ID") @PathVariable Long productId,
                                      @Parameter(description = "用户标识（以登录态为准）") @RequestParam(required = false) String userId) {
        boolean favorited = favoriteService.isFavorited(currentUserId(userId), productId);
        return Map.of("productId", productId, "favorited", favorited);
    }

    /**
     * 自助端点：用户标识取自登录态；显式传入的 userId 只能是本人。
     */
    private String currentUserId(String userId) {
        String current = SecurityUtils.requireCurrentUserUuid().toString();
        if (userId != null && !userId.isBlank()) {
            OwnershipGuard.requireSelfOrThrow(userId);
        }
        return current;
    }
}
