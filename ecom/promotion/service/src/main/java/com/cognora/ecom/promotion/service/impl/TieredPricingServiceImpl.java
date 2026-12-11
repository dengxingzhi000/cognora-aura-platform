package com.cognora.ecom.promotion.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.cognora.ecom.promotion.domain.entity.TieredPricing;
import com.cognora.ecom.promotion.mapper.TieredPricingMapper;
import com.cognora.ecom.promotion.service.ITieredPricingService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

@RequiredArgsConstructor
@Slf4j
@Service
public class TieredPricingServiceImpl extends ServiceImpl<TieredPricingMapper, TieredPricing>
        implements ITieredPricingService {

    @Override
    public Page<TieredPricing> pageQuery(int page, int size, Long activityId, Long productId) {
        LambdaQueryWrapper<TieredPricing> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(activityId != null, TieredPricing::getActivityId, activityId)
                .eq(productId != null, TieredPricing::getProductId, productId)
                .orderByAsc(TieredPricing::getMinQuantity);
        return page(new Page<>(page, size), wrapper);
    }

    @Override
    public List<TieredPricing> listByProduct(Long productId) {
        return list(new LambdaQueryWrapper<TieredPricing>()
                .eq(TieredPricing::getProductId, productId)
                .orderByAsc(TieredPricing::getMinQuantity));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public TieredPricing create(TieredPricing pricing) {
        if (pricing.getMinQuantity() == null) {
            throw new IllegalArgumentException("minQuantity must not be null");
        }
        if (pricing.getMaxQuantity() != null && pricing.getMaxQuantity() < pricing.getMinQuantity()) {
            throw new IllegalArgumentException("maxQuantity must be >= minQuantity");
        }
        save(pricing);
        return pricing;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public TieredPricing updatePricing(Long id, TieredPricing patch) {
        TieredPricing pricing = getById(id);
        if (pricing == null) {
            throw new IllegalArgumentException("Tiered pricing not found: " + id);
        }
        if (patch.getActivityId() != null) {
            pricing.setActivityId(patch.getActivityId());
        }
        if (patch.getMinQuantity() != null) {
            pricing.setMinQuantity(patch.getMinQuantity());
        }
        if (patch.getMaxQuantity() != null) {
            pricing.setMaxQuantity(patch.getMaxQuantity());
        }
        if (patch.getUnitPrice() != null) {
            pricing.setUnitPrice(patch.getUnitPrice());
        }
        if (patch.getDiscountRate() != null) {
            pricing.setDiscountRate(patch.getDiscountRate());
        }
        if (pricing.getMaxQuantity() != null
                && pricing.getMinQuantity() != null
                && pricing.getMaxQuantity() < pricing.getMinQuantity()) {
            throw new IllegalArgumentException("maxQuantity must be >= minQuantity");
        }
        updateById(pricing);
        return pricing;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void removePricing(Long id) {
        removeById(id);
    }

    @Override
    public TieredPricing resolve(Long productId, int quantity) {
        List<TieredPricing> candidates = listByProduct(productId);
        TieredPricing matched = null;
        for (TieredPricing pricing : candidates) {
            Integer min = pricing.getMinQuantity();
            Integer max = pricing.getMaxQuantity();
            if (min == null || quantity < min) {
                continue;
            }
            if (max != null && quantity > max) {
                continue;
            }
            if (matched == null || min > matched.getMinQuantity()) {
                matched = pricing;
            }
        }
        return matched;
    }

    @Override
    public BigDecimal priceFor(Long productId, int quantity, BigDecimal fallbackUnitPrice) {
        TieredPricing pricing = resolve(productId, quantity);
        if (pricing == null) {
            return fallbackUnitPrice;
        }
        if (pricing.getUnitPrice() != null) {
            return pricing.getUnitPrice();
        }
        if (pricing.getDiscountRate() != null && fallbackUnitPrice != null) {
            return fallbackUnitPrice.multiply(pricing.getDiscountRate()).setScale(2, RoundingMode.HALF_UP);
        }
        return fallbackUnitPrice;
    }
}
