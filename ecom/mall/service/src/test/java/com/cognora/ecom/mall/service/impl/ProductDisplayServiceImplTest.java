package com.cognora.ecom.mall.service.impl;

import com.cognora.ecom.mall.domain.entity.ProductDisplay;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;

class ProductDisplayServiceImplTest {

    private ProductDisplayServiceImpl serviceWith(ProductDisplay display) {
        ProductDisplayServiceImpl service = spy(new ProductDisplayServiceImpl());
        doReturn(display).when(service).getByProductId(display.getProductId());
        doReturn(true).when(service).updateById(any(ProductDisplay.class));
        return service;
    }

    private ProductDisplay capturedBy(ProductDisplayServiceImpl service) {
        ArgumentCaptor<ProductDisplay> captor = ArgumentCaptor.forClass(ProductDisplay.class);
        verify(service).updateById(captor.capture());
        return captor.getValue();
    }

    @Test
    void extremeReviewDeltaDoesNotOverflowCounter() {
        ProductDisplay display = new ProductDisplay()
                .setProductId(100L)
                .setReviewCount(Integer.MAX_VALUE - 10)
                .setSalesCount(0)
                .setRating(new BigDecimal("4.50"));
        ProductDisplayServiceImpl service = serviceWith(display);

        service.increaseReviewStats(100L, 5, Integer.MAX_VALUE, 0);

        assertThat(capturedBy(service).getReviewCount()).isEqualTo(Integer.MAX_VALUE);
    }

    @Test
    void extremeSalesDeltaDoesNotOverflowCounter() {
        ProductDisplay display = new ProductDisplay()
                .setProductId(200L)
                .setReviewCount(0)
                .setSalesCount(100)
                .setRating(new BigDecimal("4.50"));
        ProductDisplayServiceImpl service = serviceWith(display);

        service.increaseReviewStats(200L, null, 0, Integer.MAX_VALUE);

        assertThat(capturedBy(service).getSalesCount()).isEqualTo(Integer.MAX_VALUE);
    }

    @Test
    void negativeDeltaIsClampedToZero() {
        ProductDisplay display = new ProductDisplay()
                .setProductId(300L)
                .setReviewCount(5)
                .setSalesCount(5)
                .setRating(new BigDecimal("4.50"));
        ProductDisplayServiceImpl service = serviceWith(display);

        service.increaseReviewStats(300L, null, Integer.MIN_VALUE, Integer.MIN_VALUE);

        ProductDisplay saved = capturedBy(service);
        assertThat(saved.getReviewCount()).isZero();
        assertThat(saved.getSalesCount()).isZero();
    }

    @Test
    void normalDeltaStillAccumulates() {
        ProductDisplay display = new ProductDisplay()
                .setProductId(400L)
                .setReviewCount(10)
                .setSalesCount(20)
                .setRating(new BigDecimal("4.50"));
        ProductDisplayServiceImpl service = serviceWith(display);

        service.increaseReviewStats(400L, 5, 2, 3);

        ProductDisplay saved = capturedBy(service);
        assertThat(saved.getReviewCount()).isEqualTo(12);
        assertThat(saved.getSalesCount()).isEqualTo(23);
        assertThat(saved.getRating()).isEqualByComparingTo("4.17");
    }
}
