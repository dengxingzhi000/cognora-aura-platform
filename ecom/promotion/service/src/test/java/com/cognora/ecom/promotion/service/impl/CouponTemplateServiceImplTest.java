package com.cognora.ecom.promotion.service.impl;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.cognora.ecom.promotion.domain.entity.CouponTemplate;
import com.cognora.ecom.promotion.mapper.CouponMapper;
import com.cognora.ecom.promotion.mapper.CouponTemplateMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CouponTemplateServiceImplTest {

    @Mock private CouponTemplateMapper couponTemplateMapper;
    @Mock private CouponMapper couponMapper;

    private CouponTemplateServiceImpl templateService;

    @BeforeEach
    void setUp() {
        templateService = new CouponTemplateServiceImpl(couponMapper);
        ReflectionTestUtils.setField(templateService, "baseMapper", couponTemplateMapper);
    }

    @Test
    void createRejectsMissingName() {
        CouponTemplate template = new CouponTemplate().setTotalCount(100);
        assertThrows(IllegalArgumentException.class,
                () -> templateService.createTemplate(template));
    }

    @Test
    void createRejectsNonPositiveTotalCount() {
        CouponTemplate template = new CouponTemplate()
                .setTemplateName("满减券")
                .setTotalCount(0);
        assertThrows(IllegalArgumentException.class,
                () -> templateService.createTemplate(template));
    }

    @Test
    void createDefaultsIssuedCountAndDraftStatus() {
        CouponTemplate template = new CouponTemplate()
                .setTemplateName("满减券")
                .setDiscountValue(new BigDecimal("10.00"))
                .setTotalCount(100)
                .setStartTime(LocalDateTime.now())
                .setEndTime(LocalDateTime.now().plusDays(7));
        when(couponTemplateMapper.insert(any(CouponTemplate.class))).thenReturn(1);

        CouponTemplate created = templateService.createTemplate(template);

        assertEquals(0, created.getIssuedCount());
        assertEquals(0, created.getStatus());
        verify(couponTemplateMapper).insert(template);
    }

    @Test
    void updateRejectsTotalCountBelowIssuedCount() {
        CouponTemplate existing = new CouponTemplate()
                .setId(1L)
                .setTemplateName("满减券")
                .setTotalCount(100)
                .setIssuedCount(60);
        when(couponTemplateMapper.selectById(1L)).thenReturn(existing);

        CouponTemplate patch = new CouponTemplate().setTotalCount(50);

        assertThrows(IllegalArgumentException.class,
                () -> templateService.updateTemplate(1L, patch));
    }

    @Test
    void removeRejectsTemplateThatAlreadyIssuedCoupons() {
        CouponTemplate existing = new CouponTemplate().setId(1L).setTemplateName("满减券");
        when(couponTemplateMapper.selectById(1L)).thenReturn(existing);
        when(couponMapper.selectCount(any(Wrapper.class))).thenReturn(3L);

        assertThrows(IllegalStateException.class, () -> templateService.removeTemplate(1L));
        verify(couponTemplateMapper, never()).deleteById(1L);
    }

    @Test
    void pageQueryRejectsInvalidPage() {
        assertThrows(IllegalArgumentException.class,
                () -> templateService.pageQuery(0, 20, null, null));
    }

    @Test
    void getTemplateRejectsUnknownId() {
        when(couponTemplateMapper.selectById(eq(99L))).thenReturn(null);
        assertThrows(IllegalArgumentException.class, () -> templateService.getTemplate(99L));
    }
}
