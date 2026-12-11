package com.cognora.ecom.promotion.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.IService;
import com.cognora.ecom.promotion.domain.entity.TieredPricing;

import java.math.BigDecimal;
import java.util.List;

public interface ITieredPricingService extends IService<TieredPricing> {

    Page<TieredPricing> pageQuery(int page, int size, Long activityId, Long productId);

    List<TieredPricing> listByProduct(Long productId);

    TieredPricing create(TieredPricing pricing);

    /**
     * 更新阶梯价档位：活动、数量区间、单价与折扣率；未提供的字段保持原值。
     */
    TieredPricing updatePricing(Long id, TieredPricing patch);

    void removePricing(Long id);

    /**
     * 命中最优阶梯：取满足 min_quantity &lt;= quantity 的最大 min_quantity 档；
     * 未命中任何档位返回 null。
     */
    TieredPricing resolve(Long productId, int quantity);

    BigDecimal priceFor(Long productId, int quantity, BigDecimal fallbackUnitPrice);
}
