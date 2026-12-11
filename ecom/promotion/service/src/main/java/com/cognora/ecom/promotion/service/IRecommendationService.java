package com.cognora.ecom.promotion.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.IService;
import com.cognora.ecom.promotion.domain.entity.RecommendationLog;

import java.math.BigDecimal;
import java.util.List;

public interface IRecommendationService extends IService<RecommendationLog> {

    RecommendationLog log(String userId, Long productId, String recommendationType,
                          BigDecimal score, Integer position);

    Page<RecommendationLog> pageQuery(int page, int size, String userId, Long productId, Boolean clicked);

    void markClicked(Long logId);

    /**
     * 该用户最近曝光最多的商品（简易热门召回，不做离线模型）。
     */
    List<Long> topProductIds(String userId, int limit);
}
