package com.cognora.ecom.mall.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.cognora.ecom.mall.domain.entity.BrowsingHistory;
import com.cognora.ecom.mall.domain.entity.Favorite;
import com.cognora.ecom.mall.service.IBrowsingHistoryService;
import com.cognora.ecom.mall.service.IFavoriteService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 会员收藏与浏览足迹的管理端只读接口。
 *
 * <p>买家自助接口（{@code /api/v1/mall/favorites/**}、{@code /api/v1/mall/history/**}）
 * 在豁免清单里，身份只取登录态并强制「仅本人」；后台核对需要跨用户查询，
 * 因此单独挂到 {@code /api/v1/mall/member-activity/**} 并登记权限码。</p>
 */
@RequiredArgsConstructor
@Slf4j
@RestController
@RequestMapping("/api/v1/mall/member-activity")
@Tag(name = "会员行为（管理端）", description = "后台按用户核对商品收藏与浏览足迹的只读分页接口。")
public class MemberActivityAdminController {

    private final IFavoriteService favoriteService;
    private final IBrowsingHistoryService historyService;

    @Operation(summary = "分页查询收藏", description = "按用户分页查询收藏记录；userId 留空表示全部用户。")
    @GetMapping("/favorites/page")
    @PreAuthorize("hasAuthority('mall:favorite:page')")
    public Page<Favorite> favorites(
            @Parameter(description = "用户标识；留空查全部") @RequestParam(required = false) String userId,
            @Parameter(description = "页码，默认 1") @RequestParam(defaultValue = "1") int page,
            @Parameter(description = "每页数量，默认 20") @RequestParam(defaultValue = "20") int size) {
        return favoriteService.pageQuery(userId, page, size);
    }

    @Operation(summary = "分页查询浏览足迹", description = "按用户分页查询浏览足迹；userId 留空表示全部用户。")
    @GetMapping("/history/page")
    @PreAuthorize("hasAuthority('mall:history:page')")
    public Page<BrowsingHistory> history(
            @Parameter(description = "用户标识；留空查全部") @RequestParam(required = false) String userId,
            @Parameter(description = "页码，默认 1") @RequestParam(defaultValue = "1") int page,
            @Parameter(description = "每页数量，默认 20") @RequestParam(defaultValue = "20") int size) {
        return historyService.pageQuery(userId, page, size);
    }
}
