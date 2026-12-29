package com.cognora.ecom.live.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.cognora.ecom.live.domain.dto.ReviewReplyRequest;
import com.cognora.ecom.live.domain.entity.LiveReview;
import com.cognora.ecom.live.service.ILiveReviewService;
import com.cognora.platform.common.log.annotation.AuditLog;
import com.cognora.platform.common.log.util.LogUtils;
import com.cognora.platform.common.web.util.SecurityUtils;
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
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RequiredArgsConstructor
@Slf4j
@RestController
@RequestMapping("/api/v1/live")
@Tag(name = "直播评价", description = "直播评价的发表、前台展示、审核、回复与删除。")
public class LiveReviewController {

    private final ILiveReviewService reviewService;

    @Operation(summary = "发表直播评价", description = "当前登录用户对直播间打分并留言，默认待审核。")
    @PostMapping("/rooms/{roomId}/reviews")
    public LiveReview create(@Parameter(description = "直播间 ID") @PathVariable Long roomId,
                             @RequestBody LiveReview review) {
        String userId = SecurityUtils.requireCurrentUserUuid().toString();
        log.info("[API] Create live review: roomId={}, userId={}", roomId, userId);
        return reviewService.createReview(roomId, review, userId);
    }

    @Operation(summary = "前台评价列表", description = "只返回审核通过的评价。")
    @GetMapping("/rooms/{roomId}/reviews")
    public Page<LiveReview> list(@Parameter(description = "直播间 ID") @PathVariable Long roomId,
                                 @Parameter(description = "页码") @RequestParam(defaultValue = "1") int page,
                                 @Parameter(description = "每页数量") @RequestParam(defaultValue = "20") int size) {
        return reviewService.listApproved(roomId, page, size);
    }

    @Operation(summary = "删除自己的评价", description = "评价作者本人删除自己发表的直播评价。")
    @DeleteMapping("/rooms/{roomId}/reviews/{reviewId}")
    public boolean deleteOwn(@Parameter(description = "直播间 ID") @PathVariable Long roomId,
                             @Parameter(description = "评价 ID") @PathVariable Long reviewId) {
        String userId = SecurityUtils.requireCurrentUserUuid().toString();
        reviewService.deleteOwnReview(roomId, reviewId, userId);
        return true;
    }

    @Operation(summary = "分页查询直播评价", description = "管理端按直播间与审核状态分页查询。")
    @GetMapping("/reviews/page")
    @PreAuthorize("hasAuthority('live:review:page')")
    public Page<LiveReview> page(@Parameter(description = "页码") @RequestParam(defaultValue = "1") int page,
                                 @Parameter(description = "每页数量") @RequestParam(defaultValue = "20") int size,
                                 @Parameter(description = "直播间 ID") @RequestParam(required = false) Long roomId,
                                 @Parameter(description = "状态：PENDING/APPROVED/REJECTED") @RequestParam(required = false) String status) {
        return reviewService.pageQuery(page, size, roomId, status);
    }

    @Operation(summary = "审核直播评价", description = "通过或驳回评价；通过后计入直播间评分。")
    @PostMapping("/reviews/{id}/moderate")
    @PreAuthorize("hasAuthority('live:review:moderate')")
    @AuditLog(operation = "审核直播评价", businessType = "LIVE", riskLevel = 3)
    public LiveReview moderate(@Parameter(description = "评价 ID") @PathVariable Long id,
                               @Parameter(description = "APPROVED 或 REJECTED") @RequestParam String status,
                               @Parameter(description = "驳回原因") @RequestParam(required = false) String reason) {
        log.info("[API] Moderate live review: id={}, status={}", id, LogUtils.sanitizeForLog(status));
        return reviewService.moderate(id, status, reason);
    }

    @Operation(summary = "回复直播评价", description = "主播或运营回复一条评价。")
    @PostMapping("/reviews/{id}/reply")
    @PreAuthorize("hasAuthority('live:review:reply')")
    @AuditLog(operation = "回复直播评价", businessType = "LIVE", riskLevel = 2)
    public LiveReview reply(@Parameter(description = "评价 ID") @PathVariable Long id,
                            @RequestBody ReviewReplyRequest request) {
        log.info("[API] Reply live review: id={}", id);
        return reviewService.reply(id, request.getContent());
    }

    @Operation(summary = "删除直播评价", description = "管理端删除评价并重算直播间评分。")
    @DeleteMapping("/reviews/{id}")
    @PreAuthorize("hasAuthority('live:review:delete')")
    @AuditLog(operation = "删除直播评价", businessType = "LIVE", riskLevel = 4)
    public boolean delete(@Parameter(description = "评价 ID") @PathVariable Long id) {
        log.info("[API] Delete live review: id={}", id);
        reviewService.deleteReview(id);
        return true;
    }
}
