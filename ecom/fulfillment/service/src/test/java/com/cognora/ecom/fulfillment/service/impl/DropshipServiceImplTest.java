package com.cognora.ecom.fulfillment.service.impl;

import com.cognora.ecom.fulfillment.domain.entity.DropshipOrder;
import com.cognora.ecom.fulfillment.mapper.DropshipConfigMapper;
import com.cognora.ecom.fulfillment.mapper.DropshipOrderMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DropshipServiceImplTest {

    @Mock private DropshipConfigMapper dropshipConfigMapper;
    @Mock private DropshipOrderMapper dropshipOrderMapper;

    private DropshipServiceImpl dropshipService;

    @BeforeEach
    void setUp() {
        dropshipService = new DropshipServiceImpl(dropshipOrderMapper);
        ReflectionTestUtils.setField(dropshipService, "baseMapper", dropshipConfigMapper);
    }

    @Test
    void updateOrderPatchesProvidedFieldsOnly() {
        DropshipOrder existing = new DropshipOrder()
                .setId(5L)
                .setFulfillmentNo("FUL-9")
                .setSupplierId(31L)
                .setSupplierOrderNo("OLD")
                .setStatus(1);
        when(dropshipOrderMapper.selectById(5L)).thenReturn(existing);

        DropshipOrder updated = dropshipService.updateOrder(
                5L, new DropshipOrder().setSupplierOrderNo("DS-9").setStatus(2));

        assertEquals("DS-9", updated.getSupplierOrderNo());
        assertEquals(2, updated.getStatus());
        assertEquals(31L, updated.getSupplierId());
        assertNotNull(updated.getUpdatedAt());
        verify(dropshipOrderMapper).updateById(existing);
    }

    @Test
    void updateOrderRejectsUnknownId() {
        when(dropshipOrderMapper.selectById(404L)).thenReturn(null);

        assertThrows(IllegalArgumentException.class,
                () -> dropshipService.updateOrder(404L, new DropshipOrder().setStatus(2)));
        verify(dropshipOrderMapper, never()).updateById(any(DropshipOrder.class));
    }

    @Test
    void removeOrderDeletesById() {
        dropshipService.removeOrder(5L);

        verify(dropshipOrderMapper).deleteById(5L);
    }
}
