package com.cognora.ecom.live.service.impl;

import com.cognora.ecom.live.domain.entity.LiveGift;
import com.cognora.ecom.live.mapper.LiveGiftMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LiveGiftServiceImplTest {

    @Mock
    private LiveGiftMapper giftMapper;

    private LiveGiftServiceImpl giftService;

    @BeforeEach
    void setUp() {
        giftService = new LiveGiftServiceImpl();
        ReflectionTestUtils.setField(giftService, "baseMapper", giftMapper);
    }

    @Test
    void createGiftDefaultsCurrencyAndEnabled() {
        when(giftMapper.insert(any(LiveGift.class))).thenReturn(1);

        LiveGift gift = giftService.createGift(
                new LiveGift().setName("火箭").setPrice(new BigDecimal("66.00")));

        assertEquals("CNY", gift.getCurrency());
        assertEquals(Boolean.TRUE, gift.getEnabled());
    }

    @Test
    void createGiftRejectsNonPositivePrice() {
        assertThrows(IllegalArgumentException.class,
                () -> giftService.createGift(new LiveGift().setName("火箭")
                        .setPrice(BigDecimal.ZERO)));
    }

    @Test
    void updateGiftRejectsNonPositivePrice() {
        when(giftMapper.selectById(1L)).thenReturn(
                new LiveGift().setId(1L).setName("火箭").setPrice(new BigDecimal("66.00")));

        assertThrows(IllegalArgumentException.class, () -> giftService.updateGift(1L,
                new LiveGift().setPrice(new BigDecimal("-1.00"))));
    }
}
