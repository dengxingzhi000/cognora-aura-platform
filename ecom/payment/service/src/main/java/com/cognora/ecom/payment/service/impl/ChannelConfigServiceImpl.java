package com.cognora.ecom.payment.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.cognora.ecom.payment.domain.entity.ChannelConfig;
import com.cognora.ecom.payment.mapper.ChannelConfigMapper;
import com.cognora.ecom.payment.service.IChannelConfigService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;

@RequiredArgsConstructor
@Slf4j
@Service
public class ChannelConfigServiceImpl extends ServiceImpl<ChannelConfigMapper, ChannelConfig>
        implements IChannelConfigService {

    @Override
    public Page<ChannelConfig> pageQuery(int page, int size, String channelName, Integer status) {
        LambdaQueryWrapper<ChannelConfig> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(StringUtils.hasText(channelName), ChannelConfig::getChannelName, channelName)
                .eq(status != null, ChannelConfig::getStatus, status)
                .orderByDesc(ChannelConfig::getCreatedAt);
        return page(new Page<>(page, size), wrapper);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ChannelConfig createChannel(ChannelConfig config) {
        if (!StringUtils.hasText(config.getChannelName())) {
            throw new IllegalArgumentException("channelName must not be blank");
        }
        if (config.getCreatedAt() == null) {
            config.setCreatedAt(LocalDateTime.now());
        }
        if (config.getStatus() == null) {
            config.setStatus(1);
        }
        save(config);
        log.info("Payment channel created: id={}, channel={}", config.getId(), config.getChannelName());
        return config;
    }

    /**
     * 更新时不覆盖未提供的密钥字段：请求里不带密钥即保持原值。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public ChannelConfig updateChannel(Long id, ChannelConfig patch) {
        ChannelConfig config = getById(id);
        if (config == null) {
            throw new IllegalArgumentException("Channel config not found: " + id);
        }
        if (StringUtils.hasText(patch.getChannelName())) {
            config.setChannelName(patch.getChannelName());
        }
        if (patch.getChannelType() != null) {
            config.setChannelType(patch.getChannelType());
        }
        if (patch.getAppId() != null) {
            config.setAppId(patch.getAppId());
        }
        if (StringUtils.hasText(patch.getAppSecret())) {
            config.setAppSecret(patch.getAppSecret());
        }
        if (patch.getMerchantId() != null) {
            config.setMerchantId(patch.getMerchantId());
        }
        if (StringUtils.hasText(patch.getPrivateKey())) {
            config.setPrivateKey(patch.getPrivateKey());
        }
        if (StringUtils.hasText(patch.getPublicKey())) {
            config.setPublicKey(patch.getPublicKey());
        }
        if (patch.getCallbackUrl() != null) {
            config.setCallbackUrl(patch.getCallbackUrl());
        }
        if (patch.getStatus() != null) {
            config.setStatus(patch.getStatus());
        }
        updateById(config);
        return config;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void removeChannel(Long id) {
        removeById(id);
    }

    @Override
    public ChannelConfig findEnabled(String channelName) {
        return getOne(new LambdaQueryWrapper<ChannelConfig>()
                .eq(ChannelConfig::getChannelName, channelName)
                .eq(ChannelConfig::getStatus, 1)
                .orderByDesc(ChannelConfig::getCreatedAt)
                .last("LIMIT 1"));
    }
}
