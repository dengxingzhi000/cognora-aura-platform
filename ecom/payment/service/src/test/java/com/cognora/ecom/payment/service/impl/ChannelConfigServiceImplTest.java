package com.cognora.ecom.payment.service.impl;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.cognora.ecom.payment.domain.entity.ChannelConfig;
import com.cognora.ecom.payment.mapper.ChannelConfigMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ChannelConfigServiceImplTest {

    @Mock private ChannelConfigMapper channelConfigMapper;

    private ChannelConfigServiceImpl channelConfigService;

    @BeforeEach
    void setUp() {
        channelConfigService = new ChannelConfigServiceImpl();
        ReflectionTestUtils.setField(channelConfigService, "baseMapper", channelConfigMapper);
    }

    @Test
    void rejectsBlankChannelNameOnCreate() {
        assertThrows(IllegalArgumentException.class,
                () -> channelConfigService.createChannel(new ChannelConfig().setChannelName(" ")));

        verify(channelConfigMapper, never()).insert(any(ChannelConfig.class));
    }

    @Test
    void fillsCreatedAtAndStatusOnCreate() {
        when(channelConfigMapper.insert(any(ChannelConfig.class))).thenReturn(1);

        ChannelConfig created = channelConfigService.createChannel(
                new ChannelConfig().setChannelName("alipay"));

        assertNotNull(created.getCreatedAt());
        assertEquals(1, created.getStatus());
        verify(channelConfigMapper).insert(any(ChannelConfig.class));
    }

    @Test
    void keepsSuppliedCreatedAtAndStatusOnCreate() {
        LocalDateTime createdAt = LocalDateTime.of(2026, 1, 1, 9, 30);
        when(channelConfigMapper.insert(any(ChannelConfig.class))).thenReturn(1);

        ChannelConfig created = channelConfigService.createChannel(new ChannelConfig()
                .setChannelName("wechat")
                .setCreatedAt(createdAt)
                .setStatus(0));

        assertEquals(createdAt, created.getCreatedAt());
        assertEquals(0, created.getStatus());
    }

    @Test
    void rejectsUpdateOfUnknownChannel() {
        when(channelConfigMapper.selectById(9L)).thenReturn(null);

        assertThrows(IllegalArgumentException.class,
                () -> channelConfigService.updateChannel(9L, new ChannelConfig()));

        verify(channelConfigMapper, never()).updateById(any(ChannelConfig.class));
    }

    @Test
    void appliesEveryProvidedFieldOnUpdate() {
        ChannelConfig stored = new ChannelConfig().setId(1L).setChannelName("alipay");
        when(channelConfigMapper.selectById(1L)).thenReturn(stored);
        when(channelConfigMapper.updateById(any(ChannelConfig.class))).thenReturn(1);

        ChannelConfig updated = channelConfigService.updateChannel(1L, new ChannelConfig()
                .setChannelName("wechat")
                .setChannelType("WECHAT")
                .setAppId("wx-app")
                .setAppSecret("wx-secret")
                .setMerchantId("wx-merchant")
                .setPrivateKey("private")
                .setPublicKey("public")
                .setCallbackUrl("https://callback")
                .setStatus(1));

        assertEquals("wechat", updated.getChannelName());
        assertEquals("WECHAT", updated.getChannelType());
        assertEquals("wx-app", updated.getAppId());
        assertEquals("wx-secret", updated.getAppSecret());
        assertEquals("wx-merchant", updated.getMerchantId());
        assertEquals("private", updated.getPrivateKey());
        assertEquals("public", updated.getPublicKey());
        assertEquals("https://callback", updated.getCallbackUrl());
        assertEquals(1, updated.getStatus());
        verify(channelConfigMapper).updateById(stored);
    }

    @Test
    void keepsStoredSecretsWhenThePatchOmitsThem() {
        ChannelConfig stored = new ChannelConfig()
                .setId(1L)
                .setChannelName("alipay")
                .setAppSecret("old-secret")
                .setPrivateKey("old-private")
                .setPublicKey("old-public");
        when(channelConfigMapper.selectById(1L)).thenReturn(stored);
        when(channelConfigMapper.updateById(any(ChannelConfig.class))).thenReturn(1);

        ChannelConfig updated = channelConfigService.updateChannel(1L, new ChannelConfig().setStatus(0));

        assertEquals("alipay", updated.getChannelName());
        assertEquals("old-secret", updated.getAppSecret());
        assertEquals("old-private", updated.getPrivateKey());
        assertEquals("old-public", updated.getPublicKey());
        assertEquals(0, updated.getStatus());
    }

    @Test
    void removesChannelById() {
        when(channelConfigMapper.deleteById(1L)).thenReturn(1);

        channelConfigService.removeChannel(1L);

        verify(channelConfigMapper).deleteById(1L);
    }

    @Test
    void pagesWithChannelNameAndStatusFilters() {
        Page<ChannelConfig> mapperPage = new Page<>(1, 10);
        when(channelConfigMapper.selectPage(any(Page.class), any())).thenReturn(mapperPage);

        Page<ChannelConfig> result = channelConfigService.pageQuery(1, 10, "alipay", 1);

        assertSame(mapperPage, result);
        verify(channelConfigMapper).selectPage(any(Page.class), any());
    }

    @Test
    void pagesWithoutFilters() {
        Page<ChannelConfig> mapperPage = new Page<>(2, 20);
        when(channelConfigMapper.selectPage(any(Page.class), any())).thenReturn(mapperPage);

        Page<ChannelConfig> result = channelConfigService.pageQuery(2, 20, null, null);

        assertSame(mapperPage, result);
    }

    @Test
    void findsTheEnabledChannel() {
        ChannelConfig enabled = new ChannelConfig().setId(1L).setChannelName("alipay");
        when(channelConfigMapper.selectOne(any(Wrapper.class), eq(true))).thenReturn(enabled);

        assertSame(enabled, channelConfigService.findEnabled("alipay"));
    }
}
