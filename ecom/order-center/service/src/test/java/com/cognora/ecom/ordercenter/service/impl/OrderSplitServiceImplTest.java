package com.cognora.ecom.ordercenter.service.impl;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.cognora.ecom.ordercenter.domain.entity.OcOrderSplit;
import com.cognora.ecom.ordercenter.mapper.OcOrderSplitMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OrderSplitServiceImplTest {

    @Mock private OcOrderSplitMapper splitMapper;

    private OrderSplitServiceImpl splitService;

    @BeforeEach
    void setUp() {
        splitService = new OrderSplitServiceImpl();
        ReflectionTestUtils.setField(splitService, "baseMapper", splitMapper);
    }

    @Test
    void rejectsChildEqualToParent() {
        assertThrows(IllegalArgumentException.class,
                () -> splitService.createSplit("OC-1", "OC-1", "WAREHOUSE", null));
        verify(splitMapper, never()).insert(any(OcOrderSplit.class));
    }

    @Test
    void rejectsBlankChildOrderNo() {
        assertThrows(IllegalArgumentException.class,
                () -> splitService.createSplit("OC-1", " ", "WAREHOUSE", null));
    }

    @Test
    void returnsExistingSplitWithoutInsert() {
        OcOrderSplit existing = new OcOrderSplit().setId(1L)
                .setParentOrderNo("OC-1").setChildOrderNo("OC-1-A");
        when(splitMapper.selectOne(any(Wrapper.class), anyBoolean())).thenReturn(existing);

        OcOrderSplit split = splitService.createSplit("OC-1", "OC-1-A", "WAREHOUSE", "分仓");

        assertEquals(1L, split.getId());
        verify(splitMapper, never()).insert(any(OcOrderSplit.class));
    }

    @Test
    void insertsNewSplit() {
        when(splitMapper.selectOne(any(Wrapper.class), anyBoolean())).thenReturn(null);
        when(splitMapper.insert(any(OcOrderSplit.class))).thenReturn(1);

        OcOrderSplit split = splitService.createSplit("OC-1", "OC-1-B", "WAREHOUSE", "分仓");

        assertEquals("OC-1", split.getParentOrderNo());
        assertEquals("OC-1-B", split.getChildOrderNo());
        verify(splitMapper).insert(any(OcOrderSplit.class));
    }
}
