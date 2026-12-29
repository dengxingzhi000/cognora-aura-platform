package com.cognora.ecom.live.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.cognora.ecom.live.domain.entity.LiveGift;
import com.cognora.ecom.live.service.ILiveGiftService;
import com.cognora.platform.common.log.annotation.AuditLog;
import com.cognora.platform.common.log.util.LogUtils;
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

import java.util.List;

@RequiredArgsConstructor
@Slf4j
@RestController
@RequestMapping("/api/v1/live")
@Tag(name = "直播礼物", description = "直播打赏礼物目录的维护与前台可送礼物列表。")
public class LiveGiftController {

    private final ILiveGiftService giftService;

    @Operation(summary = "分页查询礼物", description = "管理端按启用状态与名称分页查询礼物。")
    @GetMapping("/gifts/page")
    @PreAuthorize("hasAuthority('live:gift:page')")
    public Page<LiveGift> page(@Parameter(description = "页码") @RequestParam(defaultValue = "1") int page,
                               @Parameter(description = "每页数量") @RequestParam(defaultValue = "20") int size,
                               @Parameter(description = "是否启用") @RequestParam(required = false) Boolean enabled,
                               @Parameter(description = "礼物名称关键字") @RequestParam(required = false) String keyword) {
        return giftService.pageQuery(page, size, enabled, keyword);
    }

    @Operation(summary = "前台礼物列表", description = "买家侧读取已启用的礼物目录。")
    @GetMapping("/gift-catalog")
    public List<LiveGift> catalog() {
        return giftService.listEnabled();
    }

    @Operation(summary = "新建礼物", description = "创建直播打赏礼物。")
    @PostMapping("/gifts")
    @PreAuthorize("hasAuthority('live:gift:create')")
    @AuditLog(operation = "新建直播礼物", businessType = "LIVE", riskLevel = 3)
    public LiveGift create(@RequestBody LiveGift gift) {
        log.info("[API] Create live gift: name={}", LogUtils.sanitizeForLog(gift.getName()));
        return giftService.createGift(gift);
    }

    @Operation(summary = "更新礼物", description = "更新礼物名称、图标、价格与启用状态。")
    @PutMapping("/gifts/{id}")
    @PreAuthorize("hasAuthority('live:gift:update')")
    @AuditLog(operation = "更新直播礼物", businessType = "LIVE", riskLevel = 2)
    public LiveGift update(@Parameter(description = "礼物 ID") @PathVariable Long id,
                           @RequestBody LiveGift patch) {
        log.info("[API] Update live gift: id={}", id);
        return giftService.updateGift(id, patch);
    }

    @Operation(summary = "删除礼物", description = "删除指定礼物；历史打赏流水保留礼物名称快照。")
    @DeleteMapping("/gifts/{id}")
    @PreAuthorize("hasAuthority('live:gift:delete')")
    @AuditLog(operation = "删除直播礼物", businessType = "LIVE", riskLevel = 4)
    public boolean delete(@Parameter(description = "礼物 ID") @PathVariable Long id) {
        log.info("[API] Delete live gift: id={}", id);
        giftService.removeGift(id);
        return true;
    }
}
