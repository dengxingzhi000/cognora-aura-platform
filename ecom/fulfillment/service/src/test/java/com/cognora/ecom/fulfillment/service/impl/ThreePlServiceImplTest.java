package com.cognora.ecom.fulfillment.service.impl;

import com.cognora.ecom.fulfillment.domain.entity.ThreePlOrder;
import com.cognora.ecom.fulfillment.mapper.ThreePlConfigMapper;
import com.cognora.ecom.fulfillment.mapper.ThreePlOrderMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ThreePlServiceImplTest {

    @Mock private ThreePlConfigMapper threePlConfigMapper;
    @Mock private ThreePlOrderMapper threePlOrderMapper;

    private ThreePlServiceImpl threePlService;

    @BeforeEach
    void setUp() {
        threePlService = new ThreePlServiceImpl(threePlOrderMapper);
        ReflectionTestUtils.setField(threePlService, "baseMapper", threePlConfigMapper);
    }

    @Test
    void updateOrderPatchesProvidedFieldsOnly() {
        ThreePlOrder existing = new ThreePlOrder()
                .setId(9L)
                .setFulfillmentNo("FUL-1")
                .setProviderOrderNo("OLD-NO")
                .setServiceType("DELIVERY")
                .setEstimatedFee(new BigDecimal("20.00"))
                .setStatus(1);
        when(threePlOrderMapper.selectById(9L)).thenReturn(existing);

        ThreePlOrder patch = new ThreePlOrder()
                .setActualFee(new BigDecimal("18.50"))
                .setStatus(3);
        ThreePlOrder updated = threePlService.updateOrder(9L, patch);

        assertEquals(new BigDecimal("18.50"), updated.getActualFee());
        assertEquals(3, updated.getStatus());
        // 未提供的字段保持原值。
        assertEquals("OLD-NO", updated.getProviderOrderNo());
        assertEquals("DELIVERY", updated.getServiceType());
        assertNotNull(updated.getUpdatedAt());
        verify(threePlOrderMapper).updateById(existing);
    }

    @Test
    void updateOrderRejectsUnknownId() {
        when(threePlOrderMapper.selectById(404L)).thenReturn(null);

        assertThrows(IllegalArgumentException.class,
                () -> threePlService.updateOrder(404L, new ThreePlOrder().setStatus(2)));
        verify(threePlOrderMapper, never()).updateById(any(ThreePlOrder.class));
    }

    @Test
    void removeOrderDeletesById() {
        threePlService.removeOrder(9L);

        verify(threePlOrderMapper).deleteById(9L);
    }
}
