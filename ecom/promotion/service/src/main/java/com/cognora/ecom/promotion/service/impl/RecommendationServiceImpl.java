package com.cognora.ecom.promotion.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.cognora.ecom.promotion.domain.entity.RecommendationLog;
import com.cognora.ecom.promotion.mapper.RecommendationLogMapper;
import com.cognora.ecom.promotion.service.IRecommendationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

@RequiredArgsConstructor
@Slf4j
@Service
public class RecommendationServiceImpl extends ServiceImpl<RecommendationLogMapper, RecommendationLog>
        implements IRecommendationService {

    @Override
    @Transactional(rollbackFor = Exception.class)
    public RecommendationLog log(String userId, Long productId, String recommendationType,
                                 BigDecimal score, Integer position) {
        RecommendationLog entry = new RecommendationLog()
                .setUserId(userId)
                .setProductId(productId)
                .setRecommendationType(recommendationType)
                .setScore(score)
                .setPosition(position)
                .setClicked(Boolean.FALSE)
                .setCreatedAt(LocalDateTime.now());
        save(entry);
        return entry;
    }

    @Override
    public Page<RecommendationLog> pageQuery(int page, int size, String userId, Long productId, Boolean clicked) {
        LambdaQueryWrapper<RecommendationLog> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(StringUtils.hasText(userId), RecommendationLog::getUserId, userId)
                .eq(productId != null, RecommendationLog::getProductId, productId)
                .eq(clicked != null, RecommendationLog::getClicked, clicked)
                .orderByDesc(RecommendationLog::getCreatedAt);
        return page(new Page<>(page, size), wrapper);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void markClicked(Long logId) {
        RecommendationLog entry = getById(logId);
        if (entry == null) {
            throw new IllegalArgumentException("Recommendation log not found: " + logId);
        }
        entry.setClicked(Boolean.TRUE);
        updateById(entry);
    }

    @Override
    public List<Long> topProductIds(String userId, int limit) {
        int size = Math.max(1, Math.min(limit, 50));
        List<RecommendationLog> recent = list(new LambdaQueryWrapper<RecommendationLog>()
                .eq(StringUtils.hasText(userId), RecommendationLog::getUserId, userId)
                .orderByDesc(RecommendationLog::getCreatedAt)
                .last("LIMIT " + size * 5));
        Set<Long> distinct = new LinkedHashSet<>();
        for (RecommendationLog entry : recent) {
            if (entry.getProductId() != null) {
                distinct.add(entry.getProductId());
            }
            if (distinct.size() >= size) {
                break;
            }
        }
        return List.copyOf(distinct);
    }
}
