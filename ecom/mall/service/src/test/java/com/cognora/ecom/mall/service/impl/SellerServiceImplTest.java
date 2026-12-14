package com.cognora.ecom.mall.service.impl;

import com.cognora.ecom.mall.mapper.SellerMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertThrows;

@ExtendWith(MockitoExtension.class)
class SellerServiceImplTest {

    @Mock
    private SellerMapper sellerMapper;

    private SellerServiceImpl sellerService;

    @BeforeEach
    void setUp() {
        sellerService = new SellerServiceImpl();
        ReflectionTestUtils.setField(sellerService, "baseMapper", sellerMapper);
    }

    @Test
    void pageQueryRejectsInvalidPage() {
        assertThrows(IllegalArgumentException.class,
                () -> sellerService.pageQuery(0, 20, null, null));
    }

    @Test
    void pageQueryRejectsOversizedPageSize() {
        assertThrows(IllegalArgumentException.class,
                () -> sellerService.pageQuery(1, 101, null, null));
    }
}
