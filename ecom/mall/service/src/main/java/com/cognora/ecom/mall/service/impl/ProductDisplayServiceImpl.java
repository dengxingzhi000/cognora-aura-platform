package com.cognora.ecom.mall.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.cognora.ecom.mall.domain.entity.ProductDisplay;
import com.cognora.ecom.mall.mapper.ProductDisplayMapper;
import com.cognora.ecom.mall.service.IProductDisplayService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@RequiredArgsConstructor
@Slf4j
@Service
public class ProductDisplayServiceImpl extends ServiceImpl<ProductDisplayMapper, ProductDisplay>
        implements IProductDisplayService {

    @Override
    public Page<ProductDisplay> pageQuery(int page, int size, Long sellerId, Integer status, String keyword) {
        LambdaQueryWrapper<ProductDisplay> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(sellerId != null, ProductDisplay::getSellerId, sellerId)
                .eq(status != null, ProductDisplay::getStatus, status)
                .and(StringUtils.hasText(keyword), w -> w
                        .like(ProductDisplay::getTitle, keyword)
                        .or().like(ProductDisplay::getSubtitle, keyword))
                .orderByDesc(ProductDisplay::getCreatedAt);
        return page(new Page<>(page, size), wrapper);
    }

    @Override
    public ProductDisplay getByProductId(Long productId) {
        return getOne(new LambdaQueryWrapper<ProductDisplay>()
                .eq(ProductDisplay::getProductId, productId)
                .last("LIMIT 1"));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ProductDisplay upsert(ProductDisplay display) {
        ProductDisplay existing = display.getProductId() == null ? null : getByProductId(display.getProductId());
        if (existing == null) {
            if (display.getCreatedAt() == null) {
                display.setCreatedAt(LocalDateTime.now());
            }
            if (display.getStatus() == null) {
                display.setStatus(1);
            }
            if (display.getSalesCount() == null) {
                display.setSalesCount(0);
            }
            if (display.getReviewCount() == null) {
                display.setReviewCount(0);
            }
            if (display.getRating() == null) {
                display.setRating(new BigDecimal("5.00"));
            }
            save(display);
            log.info("Product display created: productId={}", display.getProductId());
            return display;
        }
        existing.setTitle(display.getTitle() != null ? display.getTitle() : existing.getTitle());
        existing.setSubtitle(display.getSubtitle() != null ? display.getSubtitle() : existing.getSubtitle());
        existing.setMainImage(display.getMainImage() != null ? display.getMainImage() : existing.getMainImage());
        existing.setImagesJson(display.getImagesJson() != null ? display.getImagesJson() : existing.getImagesJson());
        existing.setPriceRange(display.getPriceRange() != null ? display.getPriceRange() : existing.getPriceRange());
        existing.setSellerId(display.getSellerId() != null ? display.getSellerId() : existing.getSellerId());
        if (display.getStatus() != null) {
            existing.setStatus(display.getStatus());
        }
        updateById(existing);
        return existing;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void removeDisplay(Long id) {
        removeById(id);
        log.info("Product display removed: id={}", id);
    }

    /**
     * 评价区改动后重算聚合：评分按累计均值近似，评论数与销量按增量累加。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void increaseReviewStats(Long productId, Integer rating, int reviewDelta, int salesDelta) {
        ProductDisplay display = productId == null ? null : getByProductId(productId);
        if (display == null) {
            return;
        }
        int reviewCount = display.getReviewCount() == null ? 0 : display.getReviewCount();
        BigDecimal current = display.getRating() == null ? new BigDecimal("5.00") : display.getRating();
        int next = addClampedNonNegative(reviewCount, reviewDelta);
        if (reviewDelta > 0 && rating != null) {
            BigDecimal total = current.multiply(BigDecimal.valueOf(reviewCount))
                    .add(BigDecimal.valueOf(rating));
            display.setRating(total.divide(BigDecimal.valueOf(Math.max(1, next)), 2, java.math.RoundingMode.HALF_UP));
        }
        display.setReviewCount(next);
        int salesCount = display.getSalesCount() == null ? 0 : display.getSalesCount();
        display.setSalesCount(addClampedNonNegative(salesCount, salesDelta));
        updateById(display);
    }

    /**
     * Adds a request-supplied delta without overflowing the stored counter.
     * <p>
     * The deltas arrive from {@code @RequestParam} and can be extreme values. Adding two
     * {@code int}s directly may overflow and wrap negative, which the previous
     * {@code Math.max(0, ...)} would silently clamp to zero. Widening to {@code long} keeps the
     * sum in range, and the guards guarantee the result fits a non-negative {@code int} before
     * it is narrowed back.
     */
    private static int addClampedNonNegative(int base, int delta) {
        long sum = (long) base + delta;
        if (sum <= 0) {
            return 0;
        }
        if (sum >= Integer.MAX_VALUE) {
            return Integer.MAX_VALUE;
        }
        return (int) sum;
    }
}
