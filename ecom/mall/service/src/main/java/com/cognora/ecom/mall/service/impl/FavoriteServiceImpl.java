package com.cognora.ecom.mall.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.cognora.ecom.mall.domain.entity.Favorite;
import com.cognora.ecom.mall.mapper.FavoriteMapper;
import com.cognora.ecom.mall.service.IFavoriteService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@RequiredArgsConstructor
@Slf4j
@Service
public class FavoriteServiceImpl extends ServiceImpl<FavoriteMapper, Favorite> implements IFavoriteService {

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean toggle(String userId, Long productId) {
        Favorite existing = getOne(new LambdaQueryWrapper<Favorite>()
                .eq(Favorite::getUserId, userId)
                .eq(Favorite::getProductId, productId)
                .last("LIMIT 1"));
        if (existing != null) {
            removeById(existing.getId());
            return false;
        }
        Favorite favorite = new Favorite()
                .setUserId(userId)
                .setProductId(productId)
                .setCreatedAt(LocalDateTime.now());
        try {
            save(favorite);
        } catch (DuplicateKeyException ex) {
            // 并发重复收藏时唯一约束兜底，按「已收藏」返回。
            log.debug("Duplicate favorite ignored: userId={}, productId={}", userId, productId);
            return true;
        }
        return true;
    }

    @Override
    public Page<Favorite> pageByUser(String userId, int page, int size) {
        return page(new Page<>(page, size), new LambdaQueryWrapper<Favorite>()
                .eq(Favorite::getUserId, userId)
                .orderByDesc(Favorite::getCreatedAt));
    }

    @Override
    public Page<Favorite> pageQuery(String userId, int page, int size) {
        if (page < 1) {
            throw new IllegalArgumentException("page must be greater than zero");
        }
        if (size < 1 || size > 100) {
            throw new IllegalArgumentException("size must be between 1 and 100");
        }
        return page(new Page<>(page, size), new LambdaQueryWrapper<Favorite>()
                .eq(userId != null && !userId.isBlank(), Favorite::getUserId, userId)
                .orderByDesc(Favorite::getCreatedAt));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void remove(String userId, Long productId) {
        remove(new LambdaQueryWrapper<Favorite>()
                .eq(Favorite::getUserId, userId)
                .eq(Favorite::getProductId, productId));
    }

    @Override
    public boolean isFavorited(String userId, Long productId) {
        return count(new LambdaQueryWrapper<Favorite>()
                .eq(Favorite::getUserId, userId)
                .eq(Favorite::getProductId, productId)) > 0;
    }
}
