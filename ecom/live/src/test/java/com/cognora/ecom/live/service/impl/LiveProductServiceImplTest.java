package com.cognora.ecom.live.service.impl;

import com.cognora.ecom.live.domain.LiveStatuses;
import com.cognora.ecom.live.domain.entity.LiveProduct;
import com.cognora.ecom.live.domain.entity.LiveRoom;
import com.cognora.ecom.live.mapper.LiveProductMapper;
import com.cognora.ecom.live.mapper.LiveRoomMapper;
import com.cognora.ecom.live.realtime.LiveEventBroadcaster;
import com.cognora.ecom.live.realtime.LiveEventType;
import com.cognora.ecom.live.realtime.event.ProductPinPayload;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LiveProductServiceImplTest {

    @Mock
    private LiveProductMapper productMapper;
    @Mock
    private LiveRoomMapper roomMapper;
    @Mock
    private LiveEventBroadcaster broadcaster;

    private LiveProductServiceImpl productService;

    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(
                new MapperBuilderAssistant(new MybatisConfiguration(), ""), LiveProduct.class);
    }

    @BeforeEach
    void setUp() {
        productService = new LiveProductServiceImpl(roomMapper, broadcaster);
        ReflectionTestUtils.setField(productService, "baseMapper", productMapper);
    }

    @Test
    void addProductRequiresExistingRoom() {
        assertThrows(IllegalArgumentException.class, () -> productService.addProduct(1L,
                new LiveProduct().setProductId(101L).setProductName("iPhone")
                        .setPrice(new BigDecimal("8999.00"))));
    }

    @Test
    void addProductDefaultsStatusAndCounters() {
        when(roomMapper.selectById(1L))
                .thenReturn(new LiveRoom().setId(1L).setStatus(LiveStatuses.ROOM_LIVE));
        when(productMapper.insert(any(LiveProduct.class))).thenReturn(1);

        LiveProduct link = productService.addProduct(1L, new LiveProduct()
                .setProductId(101L)
                .setProductName("iPhone 15 Pro")
                .setPrice(new BigDecimal("8999.00")));

        assertEquals(LiveStatuses.PRODUCT_ON_SHELF, link.getStatus());
        assertEquals(Boolean.FALSE, link.getPinned());
        assertEquals(0, link.getSortOrder());
        assertEquals(0L, link.getClickCount());
        assertTrue(link.getRoomId().equals(1L));
    }

    @Test
    void pinningOneProductClearsOtherPinsInTheRoomAndBroadcasts() {
        LiveProduct link = new LiveProduct().setId(9L).setRoomId(1L).setProductId(101L).setPinned(false);
        when(productMapper.selectById(9L)).thenReturn(link);
        when(productMapper.update(any(), any())).thenReturn(1);
        when(productMapper.updateById(any(LiveProduct.class))).thenReturn(1);

        LiveProduct pinned = productService.pin(9L, true);

        assertTrue(pinned.getPinned());
        verify(productMapper).update(any(), any());
        ArgumentCaptor<Object> payload = ArgumentCaptor.forClass(Object.class);
        verify(broadcaster).publishAfterCommit(eq(LiveEventType.PRODUCT_PIN), eq(1L), payload.capture());
        ProductPinPayload pinPayload = assertInstanceOf(ProductPinPayload.class, payload.getValue());
        assertEquals(9L, pinPayload.linkId());
        assertEquals(101L, pinPayload.productId());
        assertTrue(pinPayload.pinned());
    }

    @Test
    void pinningDoesNotBroadcastWhenProductLinkIsMissing() {
        assertThrows(IllegalArgumentException.class, () -> productService.pin(9L, true));
        verify(broadcaster, never()).publishAfterCommit(any(), any(), any());
    }

    @Test
    void updateProductRejectsNegativePrice() {
        when(productMapper.selectById(9L)).thenReturn(
                new LiveProduct().setId(9L).setRoomId(1L).setPrice(new BigDecimal("1.00")));

        assertThrows(IllegalArgumentException.class, () -> productService.updateProduct(9L,
                new LiveProduct().setPrice(new BigDecimal("-1.00"))));
    }
}
