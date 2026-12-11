package com.cognora.ecom.mall.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.cognora.ecom.mall.domain.entity.SellerShop;
import com.cognora.ecom.mall.mapper.SellerShopMapper;
import com.cognora.ecom.mall.service.ISellerShopService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.List;

@RequiredArgsConstructor
@Slf4j
@Service
public class SellerShopServiceImpl extends ServiceImpl<SellerShopMapper, SellerShop>
        implements ISellerShopService {

    @Override
    public Page<SellerShop> pageQuery(int page, int size, Long sellerId, Integer status, String keyword) {
        LambdaQueryWrapper<SellerShop> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(sellerId != null, SellerShop::getSellerId, sellerId)
                .eq(status != null, SellerShop::getStatus, status)
                .like(StringUtils.hasText(keyword), SellerShop::getShopName, keyword)
                .orderByDesc(SellerShop::getCreatedAt);
        return page(new Page<>(page, size), wrapper);
    }

    @Override
    public List<SellerShop> listBySeller(Long sellerId) {
        return list(new LambdaQueryWrapper<SellerShop>()
                .eq(SellerShop::getSellerId, sellerId)
                .orderByDesc(SellerShop::getCreatedAt));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public SellerShop createShop(SellerShop shop) {
        if (shop.getCreatedAt() == null) {
            shop.setCreatedAt(LocalDateTime.now());
        }
        if (shop.getStatus() == null) {
            shop.setStatus(1);
        }
        save(shop);
        log.info("Seller shop created: id={}, sellerId={}", shop.getId(), shop.getSellerId());
        return shop;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public SellerShop updateShop(Long id, SellerShop patch) {
        SellerShop shop = getById(id);
        if (shop == null) {
            throw new IllegalArgumentException("Shop not found: " + id);
        }
        if (StringUtils.hasText(patch.getShopName())) {
            shop.setShopName(patch.getShopName());
        }
        if (patch.getShopLogo() != null) {
            shop.setShopLogo(patch.getShopLogo());
        }
        if (patch.getShopDescription() != null) {
            shop.setShopDescription(patch.getShopDescription());
        }
        if (patch.getCategoryIds() != null) {
            shop.setCategoryIds(patch.getCategoryIds());
        }
        if (patch.getStatus() != null) {
            shop.setStatus(patch.getStatus());
        }
        updateById(shop);
        return shop;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void removeShop(Long id) {
        removeById(id);
        log.info("Seller shop removed: id={}", id);
    }
}
