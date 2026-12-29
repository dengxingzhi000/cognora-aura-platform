package com.cognora.ecom.live.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.cognora.ecom.live.domain.entity.LiveGift;
import com.cognora.ecom.live.mapper.LiveGiftMapper;
import com.cognora.ecom.live.service.ILiveGiftService;
import com.cognora.platform.common.log.util.LogUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@RequiredArgsConstructor
@Slf4j
@Service
public class LiveGiftServiceImpl extends ServiceImpl<LiveGiftMapper, LiveGift> implements ILiveGiftService {

    private static final int MAX_PAGE_SIZE = 100;

    @Override
    public Page<LiveGift> pageQuery(int page, int size, Boolean enabled, String keyword) {
        validatePage(page, size);
        LambdaQueryWrapper<LiveGift> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(enabled != null, LiveGift::getEnabled, enabled)
                .like(StringUtils.hasText(keyword), LiveGift::getName, keyword)
                .orderByAsc(LiveGift::getSortOrder)
                .orderByDesc(LiveGift::getCreatedAt);
        return page(new Page<>(page, size), wrapper);
    }

    @Override
    public List<LiveGift> listEnabled() {
        return list(new LambdaQueryWrapper<LiveGift>()
                .eq(LiveGift::getEnabled, true)
                .orderByAsc(LiveGift::getSortOrder)
                .orderByAsc(LiveGift::getId));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public LiveGift createGift(LiveGift gift) {
        if (gift == null) {
            throw new IllegalArgumentException("gift must not be null");
        }
        if (!StringUtils.hasText(gift.getName())) {
            throw new IllegalArgumentException("gift name is required");
        }
        if (gift.getPrice() == null || gift.getPrice().compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("gift price must be greater than zero");
        }
        if (!StringUtils.hasText(gift.getCurrency())) {
            gift.setCurrency("CNY");
        }
        if (gift.getEnabled() == null) {
            gift.setEnabled(Boolean.TRUE);
        }
        if (gift.getSortOrder() == null) {
            gift.setSortOrder(0);
        }
        LocalDateTime now = LocalDateTime.now();
        gift.setCreatedAt(now);
        gift.setUpdatedAt(now);
        save(gift);
        log.info("Live gift created: id={}, name={}, price={}",
                gift.getId(), LogUtils.sanitizeForLog(gift.getName()), gift.getPrice());
        return gift;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public LiveGift updateGift(Long id, LiveGift patch) {
        LiveGift gift = requireGift(id);
        if (patch == null) {
            return gift;
        }
        if (StringUtils.hasText(patch.getName())) {
            gift.setName(patch.getName());
        }
        if (patch.getIconUrl() != null) {
            gift.setIconUrl(patch.getIconUrl());
        }
        if (patch.getPrice() != null) {
            if (patch.getPrice().compareTo(BigDecimal.ZERO) <= 0) {
                throw new IllegalArgumentException("gift price must be greater than zero");
            }
            gift.setPrice(patch.getPrice());
        }
        if (StringUtils.hasText(patch.getCurrency())) {
            gift.setCurrency(patch.getCurrency());
        }
        if (patch.getSortOrder() != null) {
            gift.setSortOrder(patch.getSortOrder());
        }
        if (patch.getEnabled() != null) {
            gift.setEnabled(patch.getEnabled());
        }
        gift.setUpdatedAt(LocalDateTime.now());
        updateById(gift);
        return gift;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void removeGift(Long id) {
        requireGift(id);
        removeById(id);
        log.info("Live gift removed: id={}", id);
    }

    private LiveGift requireGift(Long id) {
        if (id == null) {
            throw new IllegalArgumentException("gift id is required");
        }
        LiveGift gift = getById(id);
        if (gift == null) {
            throw new IllegalArgumentException("Gift not found: " + id);
        }
        return gift;
    }

    private void validatePage(int page, int size) {
        if (page < 1) {
            throw new IllegalArgumentException("page must be greater than or equal to 1");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new IllegalArgumentException("size must be between 1 and " + MAX_PAGE_SIZE);
        }
    }
}
