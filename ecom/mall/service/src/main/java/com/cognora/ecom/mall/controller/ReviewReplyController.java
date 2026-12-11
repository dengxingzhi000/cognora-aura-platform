package com.cognora.ecom.mall.controller;

import com.cognora.ecom.mall.domain.entity.ReviewReply;
import com.cognora.ecom.mall.service.IReviewReplyService;
import com.cognora.platform.common.log.annotation.AuditLog;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RequiredArgsConstructor
@Slf4j
@Validated
@RestController
@RequestMapping("/api/v1/mall/reviews/{reviewId}/replies")
@Tag(name = "评价回复", description = "卖家对商品评价的公开答复接口。")
public class ReviewReplyController {

    private final IReviewReplyService replyService;

    @Operation(summary = "查询评价回复", description = "列出指定评价下的全部卖家回复。")
    @GetMapping
    public List<ReviewReply> list(@Parameter(description = "评价 ID") @PathVariable Long reviewId) {
        return replyService.listByReview(reviewId);
    }

    @Operation(summary = "发表评价回复", description = "卖家对指定评价发表公开回复。")
    @PostMapping
    @AuditLog(operation = "发表评价回复", businessType = "MALL", riskLevel = 2)
    public ReviewReply add(@Parameter(description = "评价 ID") @PathVariable Long reviewId,
                           @Valid @RequestBody AddReplyRequest request) {
        log.info("[API] Add review reply: reviewId={}, sellerId={}", reviewId, request.getSellerId());
        return replyService.addReply(reviewId, request.getSellerId(), request.getContent());
    }

    @Operation(summary = "删除评价回复", description = "删除指定评价回复。")
    @DeleteMapping("/{replyId}")
    @AuditLog(operation = "删除评价回复", businessType = "MALL", riskLevel = 3)
    public boolean delete(@Parameter(description = "评价 ID") @PathVariable Long reviewId,
                          @Parameter(description = "回复 ID") @PathVariable Long replyId) {
        log.info("[API] Delete review reply: reviewId={}, replyId={}", reviewId, replyId);
        replyService.removeReply(replyId);
        return true;
    }

    @Data
    public static class AddReplyRequest {
        @Parameter(description = "回复卖家 ID")
        private Long sellerId;

        @NotBlank(message = "回复内容不能为空")
        @Size(max = 1000, message = "回复内容长度不能超过 1000")
        private String content;
    }
}
