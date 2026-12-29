package com.cognora.ecom.live.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.cognora.ecom.live.domain.dto.CreateTipRequest;
import com.cognora.ecom.live.domain.dto.TipPaidRequest;
import com.cognora.ecom.live.domain.entity.LiveTip;
import com.cognora.ecom.live.domain.vo.LiveTipRankItem;
import com.cognora.ecom.live.service.ILiveTipService;
import com.cognora.platform.common.log.util.LogUtils;
import com.cognora.platform.common.web.ownership.OwnershipGuard;
import com.cognora.platform.common.web.util.SecurityUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RequiredArgsConstructor
@Slf4j
@RestController
@RequestMapping("/api/v1/live")
@Tag(name = "直播打赏", description = "打赏下单、打赏流水查询、打赏榜与支付成功回写。")
public class LiveTipController {

    private final ILiveTipService tipService;

    @Operation(summary = "发起打赏", description = "按礼物单价 × 数量创建打赏并在 ecom-payment 创建支付单。")
    @PostMapping("/rooms/{roomId}/tips")
    public LiveTip create(@Parameter(description = "直播间 ID") @PathVariable Long roomId,
                          @RequestBody CreateTipRequest request) {
        String userId = SecurityUtils.requireCurrentUserUuid().toString();
        log.info("[API] Create live tip: roomId={}, userId={}", roomId, userId);
        return tipService.createTip(roomId, request, userId);
    }

    @Operation(summary = "查询打赏", description = "打赏人本人按打赏单号查询支付状态。")
    @GetMapping("/tips/{tipNo}")
    public LiveTip get(@Parameter(description = "打赏单号") @PathVariable String tipNo) {
        LiveTip tip = tipService.getByTipNo(tipNo);
        if (tip == null) {
            throw new AccessDeniedException("Access denied: tip not found");
        }
        OwnershipGuard.requireSelfOrThrow(tip.getUserId());
        return tip;
    }

    @Operation(summary = "分页查询打赏", description = "管理端按直播间、用户与状态分页查询打赏流水。")
    @GetMapping("/tips/page")
    @PreAuthorize("hasAuthority('live:tip:page')")
    public Page<LiveTip> page(@Parameter(description = "页码") @RequestParam(defaultValue = "1") int page,
                              @Parameter(description = "每页数量") @RequestParam(defaultValue = "20") int size,
                              @Parameter(description = "直播间 ID") @RequestParam(required = false) Long roomId,
                              @Parameter(description = "用户 ID") @RequestParam(required = false) String userId,
                              @Parameter(description = "状态：PENDING/PAID/CANCELLED/REFUNDED") @RequestParam(required = false) String status) {
        return tipService.pageQuery(page, size, roomId, userId, status);
    }

    @Operation(summary = "直播间打赏榜", description = "按用户汇总已支付打赏金额并倒序返回。")
    @GetMapping("/rooms/{roomId}/tips/rank")
    public List<LiveTipRankItem> rank(@Parameter(description = "直播间 ID") @PathVariable Long roomId,
                                      @Parameter(description = "返回条数") @RequestParam(defaultValue = "10") int limit) {
        return tipService.rank(roomId, limit);
    }

    /**
     * 内部通道：只允许 ecom-payment 在渠道验签通过后带服务间 HMAC 签名调用。
     * 该路径登记在 ApiAccessControlProperties.internalSignaturePaths，控制器不挂 @PreAuthorize。
     */
    @Operation(summary = "打赏支付成功回写", description = "ecom-payment 支付回调验签通过后调用，幂等。")
    @PostMapping("/tips/{tipNo}/paid")
    public boolean paid(@Parameter(description = "打赏单号") @PathVariable String tipNo,
                        @RequestBody TipPaidRequest request) {
        log.info("[API] Live tip paid callback: tipNo={}, paymentNo={}",
                LogUtils.sanitizeForLog(tipNo), LogUtils.sanitizeForLog(request.getPaymentNo()));
        return tipService.markPaid(tipNo, request);
    }
}
