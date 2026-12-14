package com.cognora.ecom.live.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.cognora.ecom.live.domain.LiveStatuses;
import com.cognora.ecom.live.domain.entity.LiveProduct;
import com.cognora.ecom.live.domain.entity.LiveRoom;
import com.cognora.ecom.live.domain.vo.LiveRoomDetail;
import com.cognora.ecom.live.mapper.LiveProductMapper;
import com.cognora.ecom.live.mapper.LiveRoomMapper;
import com.cognora.ecom.live.service.ILiveRoomService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

@RequiredArgsConstructor
@Slf4j
@Service
public class LiveRoomServiceImpl extends ServiceImpl<LiveRoomMapper, LiveRoom> implements ILiveRoomService {

    private static final int MAX_PAGE_SIZE = 100;

    private final LiveProductMapper productMapper;

    @Override
    public Page<LiveRoom> pageQuery(int page, int size, String status, String keyword, String anchorId) {
        validatePage(page, size);
        LambdaQueryWrapper<LiveRoom> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(StringUtils.hasText(status), LiveRoom::getStatus, status)
                .eq(StringUtils.hasText(anchorId), LiveRoom::getAnchorId, anchorId)
                .like(StringUtils.hasText(keyword), LiveRoom::getTitle, keyword)
                .orderByDesc(LiveRoom::getCreatedAt);
        return page(new Page<>(page, size), wrapper);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public LiveRoom createRoom(LiveRoom room) {
        if (room == null) {
            throw new IllegalArgumentException("room must not be null");
        }
        if (!StringUtils.hasText(room.getTitle())) {
            throw new IllegalArgumentException("title is required");
        }
        if (!StringUtils.hasText(room.getAnchorId())) {
            throw new IllegalArgumentException("anchorId is required");
        }
        if (!StringUtils.hasText(room.getRoomNo())) {
            room.setRoomNo(nextRoomNo());
        }
        LocalDateTime now = LocalDateTime.now();
        room.setStatus(LiveStatuses.ROOM_PENDING);
        room.setViewerCount(0);
        room.setPeakViewerCount(0);
        room.setLikeCount(0L);
        room.setTipTotalAmount(BigDecimal.ZERO);
        room.setTipCount(0);
        room.setRatingAvg(BigDecimal.ZERO);
        room.setReviewCount(0);
        room.setCreatedAt(now);
        room.setUpdatedAt(now);
        save(room);
        log.info("Live room created: id={}, roomNo={}, anchorId={}",
                room.getId(), room.getRoomNo(), room.getAnchorId());
        return room;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public LiveRoom updateRoom(Long id, LiveRoom patch) {
        LiveRoom room = requireRoom(id);
        if (patch == null) {
            return room;
        }
        if (StringUtils.hasText(patch.getTitle())) {
            room.setTitle(patch.getTitle());
        }
        if (patch.getCoverUrl() != null) {
            room.setCoverUrl(patch.getCoverUrl());
        }
        if (patch.getDescription() != null) {
            room.setDescription(patch.getDescription());
        }
        if (StringUtils.hasText(patch.getAnchorId())) {
            room.setAnchorId(patch.getAnchorId());
        }
        if (patch.getAnchorName() != null) {
            room.setAnchorName(patch.getAnchorName());
        }
        if (patch.getScheduledStartAt() != null) {
            room.setScheduledStartAt(patch.getScheduledStartAt());
        }
        if (patch.getReplayUrl() != null) {
            room.setReplayUrl(patch.getReplayUrl());
        }
        room.setUpdatedAt(LocalDateTime.now());
        updateById(room);
        return room;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public LiveRoom startRoom(Long id) {
        LiveRoom room = requireRoom(id);
        if (LiveStatuses.ROOM_LIVE.equals(room.getStatus())) {
            return room;
        }
        if (!LiveStatuses.ROOM_PENDING.equals(room.getStatus())
                && !LiveStatuses.ROOM_ENDED.equals(room.getStatus())) {
            throw new IllegalStateException("Room cannot be started from status: " + room.getStatus());
        }
        room.setStatus(LiveStatuses.ROOM_LIVE);
        room.setStartedAt(LocalDateTime.now());
        room.setEndedAt(null);
        room.setUpdatedAt(LocalDateTime.now());
        updateById(room);
        log.info("Live room started: id={}", id);
        return room;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public LiveRoom endRoom(Long id) {
        LiveRoom room = requireRoom(id);
        if (LiveStatuses.ROOM_ENDED.equals(room.getStatus())) {
            return room;
        }
        if (!LiveStatuses.ROOM_LIVE.equals(room.getStatus())) {
            throw new IllegalStateException("Room is not live: " + room.getStatus());
        }
        room.setStatus(LiveStatuses.ROOM_ENDED);
        room.setEndedAt(LocalDateTime.now());
        room.setUpdatedAt(LocalDateTime.now());
        updateById(room);
        log.info("Live room ended: id={}", id);
        return room;
    }

    @Override
    public LiveRoomDetail roomDetail(Long id, boolean onShelfOnly) {
        LiveRoom room = requireRoom(id);
        LambdaQueryWrapper<LiveProduct> wrapper = new LambdaQueryWrapper<LiveProduct>()
                .eq(LiveProduct::getRoomId, id)
                .eq(onShelfOnly, LiveProduct::getStatus, LiveStatuses.PRODUCT_ON_SHELF)
                .orderByDesc(LiveProduct::getPinned)
                .orderByAsc(LiveProduct::getSortOrder)
                .orderByDesc(LiveProduct::getCreatedAt);
        List<LiveProduct> products = productMapper.selectList(wrapper);
        Long pinnedProductId = products.stream()
                .filter(product -> Boolean.TRUE.equals(product.getPinned()))
                .map(LiveProduct::getId)
                .findFirst()
                .orElse(null);
        return new LiveRoomDetail().setRoom(room).setProducts(products).setPinnedProductId(pinnedProductId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int view(Long roomId) {
        requireRoom(roomId);
        update(null, new LambdaUpdateWrapper<LiveRoom>()
                .eq(LiveRoom::getId, roomId)
                .setSql("viewer_count = COALESCE(viewer_count, 0) + 1")
                .setSql("peak_viewer_count = GREATEST(COALESCE(peak_viewer_count, 0), COALESCE(viewer_count, 0) + 1)"));
        LiveRoom room = getById(roomId);
        return room == null || room.getViewerCount() == null ? 0 : room.getViewerCount();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public long like(Long roomId) {
        requireRoom(roomId);
        update(null, new LambdaUpdateWrapper<LiveRoom>()
                .eq(LiveRoom::getId, roomId)
                .setSql("like_count = COALESCE(like_count, 0) + 1"));
        LiveRoom room = getById(roomId);
        return room == null || room.getLikeCount() == null ? 0L : room.getLikeCount();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void removeRoom(Long id) {
        requireRoom(id);
        productMapper.delete(new LambdaQueryWrapper<LiveProduct>().eq(LiveProduct::getRoomId, id));
        removeById(id);
        log.info("Live room removed: id={}", id);
    }

    private LiveRoom requireRoom(Long id) {
        if (id == null) {
            throw new IllegalArgumentException("roomId is required");
        }
        LiveRoom room = getById(id);
        if (room == null) {
            throw new IllegalArgumentException("Room not found: " + id);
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

    private static String nextRoomNo() {
        return "LR" + System.currentTimeMillis()
                + String.format("%04d", ThreadLocalRandom.current().nextInt(10_000));
    }
}
