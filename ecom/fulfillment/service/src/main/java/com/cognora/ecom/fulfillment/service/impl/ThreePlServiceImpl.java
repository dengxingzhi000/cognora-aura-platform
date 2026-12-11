package com.cognora.ecom.fulfillment.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.cognora.ecom.fulfillment.domain.entity.ThreePlConfig;
import com.cognora.ecom.fulfillment.domain.entity.ThreePlOrder;
import com.cognora.ecom.fulfillment.mapper.ThreePlConfigMapper;
import com.cognora.ecom.fulfillment.mapper.ThreePlOrderMapper;
import com.cognora.ecom.fulfillment.service.IThreePlService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;

@RequiredArgsConstructor
@Slf4j
@Service
public class ThreePlServiceImpl extends ServiceImpl<ThreePlConfigMapper, ThreePlConfig>
        implements IThreePlService {

    private final ThreePlOrderMapper threePlOrderMapper;

    @Override
    public Page<ThreePlConfig> pageConfigs(int page, int size, String providerName, Integer status) {
        LambdaQueryWrapper<ThreePlConfig> wrapper = new LambdaQueryWrapper<>();
        wrapper.like(StringUtils.hasText(providerName), ThreePlConfig::getProviderName, providerName)
                .eq(status != null, ThreePlConfig::getStatus, status)
                .orderByDesc(ThreePlConfig::getCreatedAt);
        return page(new Page<>(page, size), wrapper);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ThreePlConfig createConfig(ThreePlConfig config) {
        if (!StringUtils.hasText(config.getProviderName())) {
            throw new IllegalArgumentException("providerName must not be blank");
        }
        if (config.getCreatedAt() == null) {
            config.setCreatedAt(LocalDateTime.now());
        }
        if (config.getStatus() == null) {
            config.setStatus(1);
        }
        save(config);
        return config;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ThreePlConfig updateConfig(Long id, ThreePlConfig patch) {
        ThreePlConfig config = getById(id);
        if (config == null) {
            throw new IllegalArgumentException("3PL config not found: " + id);
        }
        if (StringUtils.hasText(patch.getProviderName())) {
            config.setProviderName(patch.getProviderName());
        }
        if (patch.getProviderType() != null) {
            config.setProviderType(patch.getProviderType());
        }
        if (patch.getApiUrl() != null) {
            config.setApiUrl(patch.getApiUrl());
        }
        if (patch.getApiKey() != null) {
            config.setApiKey(patch.getApiKey());
        }
        if (StringUtils.hasText(patch.getApiSecret())) {
            config.setApiSecret(patch.getApiSecret());
        }
        if (patch.getSupportedServices() != null) {
            config.setSupportedServices(patch.getSupportedServices());
        }
        if (patch.getStatus() != null) {
            config.setStatus(patch.getStatus());
        }
        updateById(config);
        return config;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void removeConfig(Long id) {
        removeById(id);
    }

    @Override
    public Page<ThreePlOrder> pageOrders(int page, int size, String fulfillmentNo, Integer status) {
        LambdaQueryWrapper<ThreePlOrder> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(StringUtils.hasText(fulfillmentNo), ThreePlOrder::getFulfillmentNo, fulfillmentNo)
                .eq(status != null, ThreePlOrder::getStatus, status)
                .orderByDesc(ThreePlOrder::getCreatedAt);
        return threePlOrderMapper.selectPage(new Page<>(page, size), wrapper);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ThreePlOrder createOrder(ThreePlOrder order) {
        if (!StringUtils.hasText(order.getFulfillmentNo())) {
            throw new IllegalArgumentException("fulfillmentNo must not be blank");
        }
        ThreePlOrder existing = threePlOrderMapper.selectOne(new LambdaQueryWrapper<ThreePlOrder>()
                .eq(ThreePlOrder::getFulfillmentNo, order.getFulfillmentNo())
                .eq(order.getProviderId() != null, ThreePlOrder::getProviderId, order.getProviderId())
                .last("LIMIT 1"));
        if (existing != null) {
            return existing;
        }
        if (order.getCreatedAt() == null) {
            order.setCreatedAt(LocalDateTime.now());
        }
        order.setUpdatedAt(LocalDateTime.now());
        if (order.getStatus() == null) {
            order.setStatus(1);
        }
        threePlOrderMapper.insert(order);
        log.info("3PL order created: fulfillmentNo={}, providerId={}",
                order.getFulfillmentNo(), order.getProviderId());
        return order;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ThreePlOrder updateOrder(Long id, ThreePlOrder patch) {
        ThreePlOrder order = threePlOrderMapper.selectById(id);
        if (order == null) {
            throw new IllegalArgumentException("3PL order not found: " + id);
        }
        if (StringUtils.hasText(patch.getProviderOrderNo())) {
            order.setProviderOrderNo(patch.getProviderOrderNo());
        }
        if (StringUtils.hasText(patch.getServiceType())) {
            order.setServiceType(patch.getServiceType());
        }
        if (patch.getProviderId() != null) {
            order.setProviderId(patch.getProviderId());
        }
        if (patch.getEstimatedFee() != null) {
            order.setEstimatedFee(patch.getEstimatedFee());
        }
        if (patch.getActualFee() != null) {
            order.setActualFee(patch.getActualFee());
        }
        if (patch.getStatus() != null) {
            order.setStatus(patch.getStatus());
        }
        order.setUpdatedAt(LocalDateTime.now());
        threePlOrderMapper.updateById(order);
        log.info("3PL order updated: id={}, status={}", id, order.getStatus());
        return order;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void removeOrder(Long id) {
        threePlOrderMapper.deleteById(id);
        log.info("3PL order removed: id={}", id);
    }
}
