package com.cognora.ecom.live.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.cognora.ecom.live.domain.LiveStatuses;
import com.cognora.ecom.live.domain.entity.LiveReview;
import com.cognora.ecom.live.domain.entity.LiveRoom;
import com.cognora.ecom.live.mapper.LiveReviewMapper;
import com.cognora.ecom.live.mapper.LiveRoomMapper;
import com.cognora.ecom.live.service.ILiveReviewService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.List;

@RequiredArgsConstructor
@Slf4j
@Service
public class LiveReviewServiceImpl extends ServiceImpl<LiveReviewMapper, LiveReview>
        implements ILiveReviewService {

    private static final int MAX_PAGE_SIZE = 100;

    private final LiveRoomMapper roomMapper;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public LiveReview createReview(Long roomId, LiveReview review, String userId) {
        if (!StringUtils.hasText(userId)) {
            throw new IllegalArgumentException("userId is required");
        }
        if (review == null) {
            throw new IllegalArgumentException("review must not be null");
        }
        requireRoom(roomId);
        if (review.getRating() == null || review.getRating() < 1 || review.getRating() > 5) {
            throw new IllegalArgumentException("rating must be between 1 and 5");
        }
        if (review.getContent() != null && review.getContent().length() > 2000) {
            throw new IllegalArgumentException("content must not exceed 2000 characters");
        }
        review.setRoomId(roomId);
        review.setUserId(userId);
        review.setStatus(LiveStatuses.REVIEW_PENDING);
        if (review.getAnonymous() == null) {
            review.setAnonymous(Boolean.FALSE);
        }
        review.setRejectReason(null);
        review.setReplyContent(null);
        review.setRepliedAt(null);
        review.setCreatedAt(LocalDateTime.now());
        save(review);
        log.info("Live review created: reviewId={}, roomId={}, userId={}, rating={}",
                review.getId(), roomId, userId, review.getRating());
        return review;
    }

    @Override
    public Page<LiveReview> listApproved(Long roomId, int page, int size) {
        validatePage(page, size);
        return page(new Page<>(page, size), new LambdaQueryWrapper<LiveReview>()
                .eq(LiveReview::getRoomId, roomId)
                .eq(LiveReview::getStatus, LiveStatuses.REVIEW_APPROVED)
                .orderByDesc(LiveReview::getCreatedAt));
    }

    @Override
    public Page<LiveReview> pageQuery(int page, int size, Long roomId, String status) {
        validatePage(page, size);
        LambdaQueryWrapper<LiveReview> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(roomId != null, LiveReview::getRoomId, roomId)
                .eq(StringUtils.hasText(status), LiveReview::getStatus, status)
                .orderByDesc(LiveReview::getCreatedAt);
        return page(new Page<>(page, size), wrapper);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public LiveReview moderate(Long id, String status, String reason) {
        LiveReview review = requireReview(id);
        if (!LiveStatuses.REVIEW_APPROVED.equals(status)
                && !LiveStatuses.REVIEW_REJECTED.equals(status)) {
            throw new IllegalArgumentException("status must be APPROVED or REJECTED");
        }
        review.setStatus(status);
        review.setRejectReason(LiveStatuses.REVIEW_REJECTED.equals(status) ? reason : null);
        updateById(review);
        recomputeRoomRating(review.getRoomId());
        log.info("Live review moderated: reviewId={}, status={}", id, status);
        return review;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public LiveReview reply(Long id, String content) {
        if (!StringUtils.hasText(content)) {
            throw new IllegalArgumentException("reply content is required");
        }
        LiveReview review = requireReview(id);
        review.setReplyContent(content);
        review.setRepliedAt(LocalDateTime.now());
        updateById(review);
        return review;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteReview(Long id) {
        LiveReview review = requireReview(id);
        removeById(id);
        recomputeRoomRating(review.getRoomId());
        log.info("Live review deleted: reviewId={}", id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteOwnReview(Long roomId, Long reviewId, String userId) {
        LiveReview review = requireReview(reviewId);
        if (!review.getRoomId().equals(roomId)) {
            throw new IllegalArgumentException("Review does not belong to the room");
        }
        if (!review.getUserId().equals(userId)) {
            throw new org.springframework.security.access.AccessDeniedException(
                    "Access denied: review belongs to another user");
        }
        removeById(reviewId);
        recomputeRoomRating(roomId);
    }

    private void recomputeRoomRating(Long roomId) {
        List<LiveReview> approved = list(new LambdaQueryWrapper<LiveReview>()
                .eq(LiveReview::getRoomId, roomId)
                .eq(LiveReview::getStatus, LiveStatuses.REVIEW_APPROVED));
        int count = approved.size();
        BigDecimal average = BigDecimal.ZERO;
        if (count > 0) {
            int total = approved.stream().mapToInt(LiveReview::getRating).sum();
            average = BigDecimal.valueOf(total)
                    .divide(BigDecimal.valueOf(count), 2, RoundingMode.HALF_UP);
        }
        roomMapper.update(null, new LambdaUpdateWrapper<LiveRoom>()
                .eq(LiveRoom::getId, roomId)
                .set(LiveRoom::getRatingAvg, average)
                .set(LiveRoom::getReviewCount, count));
    }

    private LiveReview requireReview(Long id) {
        if (id == null) {
            throw new IllegalArgumentException("review id is required");
        }
        LiveReview review = getById(id);
        if (review == null) {
            throw new IllegalArgumentException("Review not found: " + id);
        }
        return review;
    }

    private LiveRoom requireRoom(Long roomId) {
        if (roomId == null) {
            throw new IllegalArgumentException("roomId is required");
        }
        LiveRoom room = roomMapper.selectById(roomId);
        if (room == null) {
            throw new IllegalArgumentException("Room not found: " + roomId);
        }
        return room;
    }

    private void validatePage(int page, int size) {
        if (page < 1) {
            throw new IllegalArgumentException("page must be greater than or equal to 1");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new IllegalArgumentException("size must be between 1 and " + MAX_PAGE_SIZE);
        }
    }
}
