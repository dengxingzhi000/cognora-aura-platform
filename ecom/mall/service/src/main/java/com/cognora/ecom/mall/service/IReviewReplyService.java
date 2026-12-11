package com.cognora.ecom.mall.service;

import com.baomidou.mybatisplus.spring.service.IService;
import com.cognora.ecom.mall.domain.entity.ReviewReply;

import java.util.List;

public interface IReviewReplyService extends IService<ReviewReply> {

    List<ReviewReply> listByReview(Long reviewId);

    ReviewReply addReply(Long reviewId, Long sellerId, String content);

    void removeReply(Long replyId);
}
