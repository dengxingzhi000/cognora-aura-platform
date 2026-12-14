package com.cognora.ecom.promotion.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.cognora.ecom.promotion.domain.entity.Coupon;
import com.cognora.ecom.promotion.domain.entity.CouponTemplate;
import com.cognora.ecom.promotion.mapper.CouponMapper;
import com.cognora.ecom.promotion.mapper.CouponTemplateMapper;
import com.cognora.ecom.promotion.service.ICouponTemplateService;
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
public class CouponTemplateServiceImpl extends ServiceImpl<CouponTemplateMapper, CouponTemplate>
        implements ICouponTemplateService {

    private final CouponMapper couponMapper;

    @Override
    public Page<CouponTemplate> pageQuery(int page, int size, Integer status, String keyword) {
        validatePage(page, size);
        return page(new Page<>(page, size), new LambdaQueryWrapper<CouponTemplate>()
                .like(StringUtils.hasText(keyword), CouponTemplate::getTemplateName, keyword)
                .eq(status != null, CouponTemplate::getStatus, status)
                .orderByDesc(CouponTemplate::getCreatedAt));
    }

    @Override
    public CouponTemplate getTemplate(Long id) {
        CouponTemplate template = getById(id);
        if (template == null) {
            throw new IllegalArgumentException("Coupon template not found: " + id);
        }
        return template;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public CouponTemplate createTemplate(CouponTemplate template) {
        if (template == null || !StringUtils.hasText(template.getTemplateName())) {
            throw new IllegalArgumentException("templateName is required");
        }
        requireNonNegative(template.getDiscountValue(), "discountValue");
        requireNonNegative(template.getMinAmount(), "minAmount");
        if (template.getTotalCount() == null || template.getTotalCount() <= 0) {
            throw new IllegalArgumentException("totalCount must be greater than zero");
        }
        if (template.getStartTime() != null && template.getEndTime() != null
                && !template.getStartTime().isBefore(template.getEndTime())) {
            throw new IllegalArgumentException("startTime must be before endTime");
        }
        template.setIssuedCount(0);
        if (template.getStatus() == null) {
            template.setStatus(0);
        }
        template.setCreatedAt(LocalDateTime.now());
        save(template);
        log.info("Coupon template created: id={}, name={}", template.getId(), template.getTemplateName());
        return template;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public CouponTemplate updateTemplate(Long id, CouponTemplate patch) {
        CouponTemplate template = getTemplate(id);
        if (StringUtils.hasText(patch.getTemplateName())) {
            template.setTemplateName(patch.getTemplateName());
        }
        if (StringUtils.hasText(patch.getCouponType())) {
            template.setCouponType(patch.getCouponType());
        }
        if (patch.getDiscountValue() != null) {
            requireNonNegative(patch.getDiscountValue(), "discountValue");
            template.setDiscountValue(patch.getDiscountValue());
        }
        if (patch.getMinAmount() != null) {
            requireNonNegative(patch.getMinAmount(), "minAmount");
            template.setMinAmount(patch.getMinAmount());
        }
        if (patch.getMaxDiscount() != null) {
            requireNonNegative(patch.getMaxDiscount(), "maxDiscount");
            template.setMaxDiscount(patch.getMaxDiscount());
        }
        if (patch.getTotalCount() != null) {
            int issued = template.getIssuedCount() == null ? 0 : template.getIssuedCount();
            if (patch.getTotalCount() < issued) {
                throw new IllegalArgumentException(
                        "totalCount cannot be less than issuedCount: " + issued);
            }
            template.setTotalCount(patch.getTotalCount());
        }
        if (patch.getStartTime() != null) {
            template.setStartTime(patch.getStartTime());
        }
        if (patch.getEndTime() != null) {
            template.setEndTime(patch.getEndTime());
        }
        if (template.getStartTime() != null && template.getEndTime() != null
                && !template.getStartTime().isBefore(template.getEndTime())) {
            throw new IllegalArgumentException("startTime must be before endTime");
        }
        if (patch.getStatus() != null) {
            template.setStatus(patch.getStatus());
        }
        updateById(template);
        return template;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void removeTemplate(Long id) {
        getTemplate(id);
        Long issued = couponMapper.selectCount(new LambdaQueryWrapper<Coupon>()
                .eq(Coupon::getTemplateId, id));
        if (issued != null && issued > 0) {
            throw new IllegalStateException(
                    "Coupon template already issued " + issued + " coupons; disable it instead of deleting");
        }
        removeById(id);
        log.info("Coupon template removed: id={}", id);
    }

    private void validatePage(int page, int size) {
        if (page < 1) {
            throw new IllegalArgumentException("page must be greater than zero");
        }
        if (size < 1 || size > 100) {
            throw new IllegalArgumentException("size must be between 1 and 100");
        }
    }

    private void requireNonNegative(BigDecimal value, String field) {
        if (value != null && value.signum() < 0) {
            throw new IllegalArgumentException(field + " must not be negative");
        }
    }
}
