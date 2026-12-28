package com.cognora.ecom.live.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.cognora.ecom.live.domain.LiveStatuses;
import com.cognora.ecom.live.domain.entity.LiveProduct;
import com.cognora.ecom.live.domain.entity.LiveRoom;
import com.cognora.ecom.live.mapper.LiveProductMapper;
import com.cognora.ecom.live.mapper.LiveRoomMapper;
import com.cognora.ecom.live.realtime.LiveEventBroadcaster;
import com.cognora.ecom.live.realtime.LiveEventType;
import com.cognora.ecom.live.realtime.event.ProductPinPayload;
import com.cognora.ecom.live.service.ILiveProductService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@RequiredArgsConstructor
@Slf4j
@Service
public class LiveProductServiceImpl extends ServiceImpl<LiveProductMapper, LiveProduct>
        implements ILiveProductService {

    private static final int MAX_PAGE_SIZE = 100;

    private final LiveRoomMapper roomMapper;
    private final LiveEventBroadcaster broadcaster;

    @Override
    public Page<LiveProduct> pageQuery(int page, int size, Long roomId, String status) {
        validatePage(page, size);
        LambdaQueryWrapper<LiveProduct> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(roomId != null, LiveProduct::getRoomId, roomId)
                .eq(StringUtils.hasText(status), LiveProduct::getStatus, status)
                .orderByDesc(LiveProduct::getPinned)
                .orderByAsc(LiveProduct::getSortOrder)
                .orderByDesc(LiveProduct::getCreatedAt);
        return page(new Page<>(page, size), wrapper);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public LiveProduct addProduct(Long roomId, LiveProduct link) {
        requireRoom(roomId);
        if (link == null) {
            throw new IllegalArgumentException("product link must not be null");
        }
        if (link.getProductId() == null) {
            throw new IllegalArgumentException("productId is required");
        }
        if (!StringUtils.hasText(link.getProductName())) {
            throw new IllegalArgumentException("productName is required");
        }
        if (link.getPrice() == null || link.getPrice().compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("price must be greater than or equal to zero");
        }
        link.setRoomId(roomId);
        if (!StringUtils.hasText(link.getStatus())) {
            link.setStatus(LiveStatuses.PRODUCT_ON_SHELF);
        }
        if (link.getPinned() == null) {
            link.setPinned(Boolean.FALSE);
        }
        if (link.getSortOrder() == null) {
            link.setSortOrder(0);
        }
        if (link.getStock() == null) {
            link.setStock(0);
        }
        link.setClickCount(0L);
        link.setSoldCount(0);
        LocalDateTime now = LocalDateTime.now();
        link.setCreatedAt(now);
        link.setUpdatedAt(now);
        if (Boolean.TRUE.equals(link.getPinned())) {
            clearPinned(roomId);
        }
        save(link);
        log.info("Live product linked: roomId={}, productId={}, linkId={}",
                roomId, link.getProductId(), link.getId());
        return link;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public LiveProduct updateProduct(Long id, LiveProduct patch) {
        LiveProduct link = requireProduct(id);
        if (patch == null) {
            return link;
        }
        if (StringUtils.hasText(patch.getProductName())) {
            link.setProductName(patch.getProductName());
        }
        if (patch.getSkuName() != null) {
            link.setSkuName(patch.getSkuName());
        }
        if (patch.getImageUrl() != null) {
            link.setImageUrl(patch.getImageUrl());
        }
        if (patch.getPrice() != null) {
            if (patch.getPrice().compareTo(BigDecimal.ZERO) < 0) {
                throw new IllegalArgumentException("price must be greater than or equal to zero");
            }
            link.setPrice(patch.getPrice());
        }
        if (patch.getOriginalPrice() != null) {
            link.setOriginalPrice(patch.getOriginalPrice());
        }
        if (patch.getStock() != null) {
            link.setStock(patch.getStock());
        }
        if (patch.getSortOrder() != null) {
            link.setSortOrder(patch.getSortOrder());
        }
        if (StringUtils.hasText(patch.getStatus())) {
            link.setStatus(patch.getStatus());
        }
        if (patch.getPinned() != null) {
            if (Boolean.TRUE.equals(patch.getPinned())) {
                clearPinned(link.getRoomId());
            }
            link.setPinned(patch.getPinned());
        }
        link.setUpdatedAt(LocalDateTime.now());
        updateById(link);
        return link;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public LiveProduct pin(Long id, boolean pinned) {
        LiveProduct link = requireProduct(id);
        if (pinned) {
            clearPinned(link.getRoomId());
        }
        link.setPinned(pinned);
        link.setUpdatedAt(LocalDateTime.now());
        updateById(link);
        broadcaster.publishAfterCommit(LiveEventType.PRODUCT_PIN, link.getRoomId(),
                new ProductPinPayload(link.getId(), link.getProductId(), pinned));
        log.info("Live product pin changed: linkId={}, pinned={}", id, pinned);
        return link;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public LiveProduct click(Long id) {
        requireProduct(id);
        update(null, new LambdaUpdateWrapper<LiveProduct>()
                .eq(LiveProduct::getId, id)
                .setSql("click_count = COALESCE(click_count, 0) + 1"));
        return getById(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void removeProduct(Long id) {
        requireProduct(id);
        removeById(id);
        log.info("Live product unlinked: linkId={}", id);
    }

    private void clearPinned(Long roomId) {
        update(null, new LambdaUpdateWrapper<LiveProduct>()
                .eq(LiveProduct::getRoomId, roomId)
                .eq(LiveProduct::getPinned, true)
                .set(LiveProduct::getPinned, false));
    }

    private LiveProduct requireProduct(Long id) {
        if (id == null) {
            throw new IllegalArgumentException("product link id is required");
        }
        LiveProduct link = getById(id);
        if (link == null) {
            throw new IllegalArgumentException("Product link not found: " + id);
        }
        return link;
    }

    private LiveRoom requireRoom(Long roomId) {
        if (roomId == null) {
            throw new IllegalArgumentException("roomId is required");
        }
        LiveRoom room = roomMapper.selectById(roomId);
        if (room == null) {
            throw new IllegalArgumentException("Room not found: " + roomId);
        }
        return room;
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
