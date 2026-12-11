package com.cognora.ecom.promotion.service.impl;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.cognora.ecom.promotion.domain.entity.TieredPricing;
import com.cognora.ecom.promotion.mapper.TieredPricingMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TieredPricingServiceImplTest {

    @Mock private TieredPricingMapper pricingMapper;

    private TieredPricingServiceImpl pricingService;

    @BeforeEach
    void setUp() {
        pricingService = new TieredPricingServiceImpl();
        ReflectionTestUtils.setField(pricingService, "baseMapper", pricingMapper);
    }

    @Test
    void resolvePicksHighestMatchingTier() {
        when(pricingMapper.selectList(any(Wrapper.class))).thenReturn(List.of(
                tier(1, 4, "1899.00"),
                tier(5, 19, "1799.00"),
                tier(20, null, "1699.00")));

        TieredPricing matched = pricingService.resolve(104L, 10);

        assertEquals(5, matched.getMinQuantity());
        assertEquals(new BigDecimal("1799.00"), matched.getUnitPrice());
    }

    @Test
    void resolveReturnsNullWhenQuantityBelowEveryTier() {
        when(pricingMapper.selectList(any(Wrapper.class))).thenReturn(List.of(tier(5, 19, "1799.00")));

        assertNull(pricingService.resolve(104L, 1));
    }

    @Test
    void priceForAppliesDiscountRateWhenUnitPriceMissing() {
        when(pricingMapper.selectList(any(Wrapper.class))).thenReturn(List.of(
                new TieredPricing().setProductId(104L).setMinQuantity(10)
                        .setDiscountRate(new BigDecimal("0.90"))));

        BigDecimal price = pricingService.priceFor(104L, 12, new BigDecimal("100.00"));

        assertEquals(new BigDecimal("90.00"), price);
    }

    @Test
    void priceForFallsBackWhenNoTierMatches() {
        when(pricingMapper.selectList(any(Wrapper.class))).thenReturn(List.of(tier(5, 19, "1799.00")));

        BigDecimal price = pricingService.priceFor(104L, 1, new BigDecimal("1899.00"));

        assertEquals(new BigDecimal("1899.00"), price);
    }

    @Test
    void updatePricingPatchesProvidedFields() {
        TieredPricing existing = tier(1, 4, "1899.00").setId(11L);
        when(pricingMapper.selectById(11L)).thenReturn(existing);

        TieredPricing updated = pricingService.updatePricing(
                11L, new TieredPricing().setMaxQuantity(9).setUnitPrice(new BigDecimal("1799.00")));

        assertEquals(1, updated.getMinQuantity());
        assertEquals(9, updated.getMaxQuantity());
        assertEquals(new BigDecimal("1799.00"), updated.getUnitPrice());
        verify(pricingMapper).updateById(existing);
    }

    @Test
    void updatePricingRejectsInvertedRange() {
        TieredPricing existing = tier(10, 19, "1799.00").setId(12L);
        when(pricingMapper.selectById(12L)).thenReturn(existing);

        assertThrows(IllegalArgumentException.class,
                () -> pricingService.updatePricing(12L, new TieredPricing().setMaxQuantity(5)));
        verify(pricingMapper, never()).updateById(any(TieredPricing.class));
    }

    private TieredPricing tier(int min, Integer max, String unitPrice) {
        return new TieredPricing()
                .setProductId(104L)
                .setMinQuantity(min)
                .setMaxQuantity(max)
                .setUnitPrice(new BigDecimal(unitPrice));
    }
}
