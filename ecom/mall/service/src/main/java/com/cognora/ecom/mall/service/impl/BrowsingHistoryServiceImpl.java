package com.cognora.ecom.mall.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.cognora.ecom.mall.domain.entity.BrowsingHistory;
import com.cognora.ecom.mall.mapper.BrowsingHistoryMapper;
import com.cognora.ecom.mall.service.IBrowsingHistoryService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@RequiredArgsConstructor
@Slf4j
@Service
public class BrowsingHistoryServiceImpl extends ServiceImpl<BrowsingHistoryMapper, BrowsingHistory>
        implements IBrowsingHistoryService {

    /**
     * 同一用户对同一商品只保留最新一条足迹：先删旧记录再插入，避免列表里出现重复。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public BrowsingHistory record(String userId, Long productId, Long categoryId) {
        remove(new LambdaQueryWrapper<BrowsingHistory>()
                .eq(BrowsingHistory::getUserId, userId)
                .eq(BrowsingHistory::getProductId, productId));
        BrowsingHistory history = new BrowsingHistory()
                .setUserId(userId)
                .setProductId(productId)
                .setCategoryId(categoryId)
                .setCreatedAt(LocalDateTime.now());
        save(history);
        return history;
    }

    @Override
    public Page<BrowsingHistory> pageByUser(String userId, int page, int size) {
        return page(new Page<>(page, size), new LambdaQueryWrapper<BrowsingHistory>()
                .eq(BrowsingHistory::getUserId, userId)
                .orderByDesc(BrowsingHistory::getCreatedAt));
    }

    @Override
    public Page<BrowsingHistory> pageQuery(String userId, int page, int size) {
        if (page < 1) {
            throw new IllegalArgumentException("page must be greater than zero");
        }
        if (size < 1 || size > 100) {
            throw new IllegalArgumentException("size must be between 1 and 100");
        }
        return page(new Page<>(page, size), new LambdaQueryWrapper<BrowsingHistory>()
                .eq(userId != null && !userId.isBlank(), BrowsingHistory::getUserId, userId)
                .orderByDesc(BrowsingHistory::getCreatedAt));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void clearByUser(String userId) {
        remove(new LambdaQueryWrapper<BrowsingHistory>().eq(BrowsingHistory::getUserId, userId));
        log.info("Browsing history cleared: userId={}", userId);
    }
}
