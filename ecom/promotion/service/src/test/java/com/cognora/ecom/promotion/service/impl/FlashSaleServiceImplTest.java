package com.cognora.ecom.promotion.service.impl;

import com.cognora.ecom.promotion.domain.entity.FlashSale;
import com.cognora.ecom.promotion.mapper.FlashSaleMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FlashSaleServiceImplTest {

    @Mock private FlashSaleMapper flashSaleMapper;
    @Mock private RedisTemplate<String, Object> redisTemplate;

    private FlashSaleServiceImpl flashSaleService;

    @BeforeEach
    void setUp() {
        flashSaleService = new FlashSaleServiceImpl(redisTemplate);
        ReflectionTestUtils.setField(flashSaleService, "baseMapper", flashSaleMapper);
    }

    @Test
    void createRejectsMissingProductOrSku() {
        FlashSale flashSale = new FlashSale().setFlashStock(10);
        assertThrows(IllegalArgumentException.class,
                () -> flashSaleService.createFlashSale(flashSale));
    }

    @Test
    void createRejectsNonPositiveStock() {
        FlashSale flashSale = new FlashSale().setProductId(1L).setSkuId(2L).setFlashStock(0);
        assertThrows(IllegalArgumentException.class,
                () -> flashSaleService.createFlashSale(flashSale));
    }

    @Test
    void createRejectsInvertedWindow() {
        FlashSale flashSale = new FlashSale()
                .setProductId(1L).setSkuId(2L)
                .setFlashPrice(new BigDecimal("9.90"))
                .setFlashStock(10)
                .setStartTime(LocalDateTime.now().plusDays(1))
                .setEndTime(LocalDateTime.now());
        assertThrows(IllegalArgumentException.class,
                () -> flashSaleService.createFlashSale(flashSale));
    }

    @Test
    void createDefaultsSoldCountAndDraftStatus() {
        FlashSale flashSale = new FlashSale()
                .setProductId(1L).setSkuId(2L)
                .setFlashPrice(new BigDecimal("9.90"))
                .setFlashStock(10)
                .setStartTime(LocalDateTime.now())
                .setEndTime(LocalDateTime.now().plusHours(1));
        when(flashSaleMapper.insert(org.mockito.ArgumentMatchers.any(FlashSale.class))).thenReturn(1);

        FlashSale created = flashSaleService.createFlashSale(flashSale);

        assertEquals(0, created.getSoldCount());
        assertEquals(0, created.getStatus());
    }

    @Test
    void updateRejectsStockBelowSoldCount() {
        FlashSale existing = new FlashSale().setId(1L).setFlashStock(10).setSoldCount(8);
        when(flashSaleMapper.selectById(1L)).thenReturn(existing);

        FlashSale patch = new FlashSale().setFlashStock(5);

        assertThrows(IllegalArgumentException.class,
                () -> flashSaleService.updateFlashSale(1L, patch));
    }

    @Test
    void updateStatusRejectsUnknownStatus() {
        when(flashSaleMapper.selectById(1L)).thenReturn(new FlashSale().setId(1L));
        assertThrows(IllegalArgumentException.class,
                () -> flashSaleService.updateStatus(1L, 2));
    }

    @Test
    void pageQueryRejectsOversizedPageSize() {
        assertThrows(IllegalArgumentException.class,
                () -> flashSaleService.pageQuery(1, 101, null, null));
    }
}
