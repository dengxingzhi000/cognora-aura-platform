package com.cognora.ecom.fulfillment.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.cognora.ecom.fulfillment.domain.entity.DropshipConfig;
import com.cognora.ecom.fulfillment.domain.entity.DropshipOrder;
import com.cognora.ecom.fulfillment.mapper.DropshipConfigMapper;
import com.cognora.ecom.fulfillment.mapper.DropshipOrderMapper;
import com.cognora.ecom.fulfillment.service.IDropshipService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;

@RequiredArgsConstructor
@Slf4j
@Service
public class DropshipServiceImpl extends ServiceImpl<DropshipConfigMapper, DropshipConfig>
        implements IDropshipService {

    private final DropshipOrderMapper dropshipOrderMapper;

    @Override
    public Page<DropshipConfig> pageConfigs(int page, int size, Long supplierId, Long productId, Integer status) {
        LambdaQueryWrapper<DropshipConfig> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(supplierId != null, DropshipConfig::getSupplierId, supplierId)
                .eq(productId != null, DropshipConfig::getProductId, productId)
                .eq(status != null, DropshipConfig::getStatus, status)
                .orderByDesc(DropshipConfig::getCreatedAt);
        return page(new Page<>(page, size), wrapper);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DropshipConfig createConfig(DropshipConfig config) {
        if (config.getSupplierId() == null || config.getProductId() == null) {
            throw new IllegalArgumentException("supplierId and productId are required");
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
    public DropshipConfig updateConfig(Long id, DropshipConfig patch) {
        DropshipConfig config = getById(id);
        if (config == null) {
            throw new IllegalArgumentException("Dropship config not found: " + id);
        }
        if (patch.getMinQuantity() != null) {
            config.setMinQuantity(patch.getMinQuantity());
        }
        if (patch.getLeadTime() != null) {
            config.setLeadTime(patch.getLeadTime());
        }
        if (patch.getShippingMethod() != null) {
            config.setShippingMethod(patch.getShippingMethod());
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
    public Page<DropshipOrder> pageOrders(int page, int size, String fulfillmentNo, Integer status) {
        LambdaQueryWrapper<DropshipOrder> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(StringUtils.hasText(fulfillmentNo), DropshipOrder::getFulfillmentNo, fulfillmentNo)
                .eq(status != null, DropshipOrder::getStatus, status)
                .orderByDesc(DropshipOrder::getCreatedAt);
        return dropshipOrderMapper.selectPage(new Page<>(page, size), wrapper);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DropshipOrder createOrder(DropshipOrder order) {
        if (!StringUtils.hasText(order.getFulfillmentNo())) {
            throw new IllegalArgumentException("fulfillmentNo must not be blank");
        }
        DropshipOrder existing = dropshipOrderMapper.selectOne(new LambdaQueryWrapper<DropshipOrder>()
                .eq(DropshipOrder::getFulfillmentNo, order.getFulfillmentNo())
                .eq(order.getSupplierId() != null, DropshipOrder::getSupplierId, order.getSupplierId())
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
        dropshipOrderMapper.insert(order);
        log.info("Dropship order created: fulfillmentNo={}, supplierId={}",
                order.getFulfillmentNo(), order.getSupplierId());
        return order;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public DropshipOrder updateOrder(Long id, DropshipOrder patch) {
        DropshipOrder order = dropshipOrderMapper.selectById(id);
        if (order == null) {
            throw new IllegalArgumentException("Dropship order not found: " + id);
        }
        if (StringUtils.hasText(patch.getSupplierOrderNo())) {
            order.setSupplierOrderNo(patch.getSupplierOrderNo());
        }
        if (patch.getSupplierId() != null) {
            order.setSupplierId(patch.getSupplierId());
        }
        if (patch.getStatus() != null) {
            order.setStatus(patch.getStatus());
        }
        order.setUpdatedAt(LocalDateTime.now());
        dropshipOrderMapper.updateById(order);
        log.info("Dropship order updated: id={}, status={}", id, order.getStatus());
        return order;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void removeOrder(Long id) {
        dropshipOrderMapper.deleteById(id);
        log.info("Dropship order removed: id={}", id);
    }
}
