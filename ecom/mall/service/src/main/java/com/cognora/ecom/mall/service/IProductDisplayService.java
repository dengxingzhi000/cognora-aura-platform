package com.cognora.ecom.mall.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.IService;
import com.cognora.ecom.mall.domain.entity.ProductDisplay;

public interface IProductDisplayService extends IService<ProductDisplay> {

    Page<ProductDisplay> pageQuery(int page, int size, Long sellerId, Integer status, String keyword);

    ProductDisplay getByProductId(Long productId);

    /**
     * 按 productId 幂等写入展示位：已存在则更新，不存在则新建。
     */
    ProductDisplay upsert(ProductDisplay display);

    void increaseReviewStats(Long productId, Integer rating, int reviewDelta, int salesDelta);

    void removeDisplay(Long id);
}
