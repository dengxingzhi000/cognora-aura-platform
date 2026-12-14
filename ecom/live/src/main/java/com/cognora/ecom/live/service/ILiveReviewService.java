package com.cognora.ecom.live.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.IService;
import com.cognora.ecom.live.domain.entity.LiveReview;

public interface ILiveReviewService extends IService<LiveReview> {

    LiveReview createReview(Long roomId, LiveReview review, String userId);

    Page<LiveReview> listApproved(Long roomId, int page, int size);

    Page<LiveReview> pageQuery(int page, int size, Long roomId, String status);

    LiveReview moderate(Long id, String status, String reason);

    LiveReview reply(Long id, String content);

    void deleteReview(Long id);

    void deleteOwnReview(Long roomId, Long reviewId, String userId);
}
