package com.cognora.ecom.mall.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.cognora.ecom.mall.domain.entity.Seller;
import com.cognora.ecom.mall.mapper.SellerMapper;
import com.cognora.ecom.mall.service.ISellerService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@RequiredArgsConstructor
@Slf4j
@Service
public class SellerServiceImpl extends ServiceImpl<SellerMapper, Seller> implements ISellerService {

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Seller registerSeller(Seller seller) {
        if (seller == null || seller.getSellerName() == null || seller.getSellerName().isBlank()) {
            throw new IllegalArgumentException("sellerName is required");
        }
        LocalDateTime now = LocalDateTime.now();
        seller.setStatus(1);
        seller.setCreatedAt(now);
        seller.setUpdatedAt(now);
        save(seller);
        log.info("Seller registered: sellerId={}, name={}", (seller.getId() + "").replace("\r", "_").replace("\n", "_"), (seller.getSellerName() + "").replace("\r", "_").replace("\n", "_"));
        return seller;
    }

    @Override
    public Seller getSeller(Long sellerId) {
        return getById(sellerId);
    }

    @Override
    public Page<Seller> pageQuery(int page, int size, String keyword, Integer status) {
        if (page < 1) {
            throw new IllegalArgumentException("page must be greater than zero");
        }
        if (size < 1 || size > 100) {
            throw new IllegalArgumentException("size must be between 1 and 100");
        }
        return page(new Page<>(page, size), new LambdaQueryWrapper<Seller>()
                .like(keyword != null && !keyword.isBlank(), Seller::getSellerName, keyword)
                .eq(status != null, Seller::getStatus, status)
                .orderByDesc(Seller::getCreatedAt));
    }
}
