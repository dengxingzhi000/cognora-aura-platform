package com.cognora.ecom.mall.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.cognora.ecom.mall.domain.entity.ReviewReply;
import com.cognora.ecom.mall.mapper.ReviewReplyMapper;
import com.cognora.ecom.mall.service.IReviewReplyService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.List;

@RequiredArgsConstructor
@Slf4j
@Service
public class ReviewReplyServiceImpl extends ServiceImpl<ReviewReplyMapper, ReviewReply>
        implements IReviewReplyService {

    @Override
    public List<ReviewReply> listByReview(Long reviewId) {
        return list(new LambdaQueryWrapper<ReviewReply>()
                .eq(ReviewReply::getReviewId, reviewId)
                .orderByAsc(ReviewReply::getCreatedAt));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ReviewReply addReply(Long reviewId, Long sellerId, String content) {
        if (reviewId == null) {
            throw new IllegalArgumentException("reviewId must not be null");
        }
        if (!StringUtils.hasText(content)) {
            throw new IllegalArgumentException("content must not be blank");
        }
        ReviewReply reply = new ReviewReply()
                .setReviewId(reviewId)
                .setSellerId(sellerId)
                .setContent(content.trim())
                .setCreatedAt(LocalDateTime.now());
        save(reply);
        log.info("Review reply added: reviewId={}, sellerId={}", reviewId, sellerId);
        return reply;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void removeReply(Long replyId) {
        removeById(replyId);
    }
}
