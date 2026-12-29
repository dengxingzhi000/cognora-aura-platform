package com.cognora.ecom.live.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.cognora.ecom.live.domain.LiveStatuses;
import com.cognora.ecom.live.domain.entity.LiveProduct;
import com.cognora.ecom.live.domain.entity.LiveRoom;
import com.cognora.ecom.live.domain.vo.LiveRoomDetail;
import com.cognora.ecom.live.domain.vo.PresenceSnapshot;
import com.cognora.ecom.live.mapper.LiveProductMapper;
import com.cognora.ecom.live.mapper.LiveRoomMapper;
import com.cognora.ecom.live.realtime.LiveEventBroadcaster;
import com.cognora.ecom.live.realtime.LiveEventType;
import com.cognora.ecom.live.realtime.event.RoomStatusPayload;
import com.cognora.ecom.live.service.ILiveLikeService;
import com.cognora.ecom.live.service.ILivePresenceService;
import com.cognora.ecom.live.service.ILiveRoomService;
import com.cognora.platform.common.exception.BusinessException;
import com.cognora.platform.common.log.util.LogUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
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
    private final ILiveLikeService likeService;
    private final ILivePresenceService presenceService;
    private final LiveEventBroadcaster broadcaster;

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
                room.getId(), LogUtils.sanitizeForLog(room.getRoomNo()),
                LogUtils.sanitizeForLog(room.getAnchorId()));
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
        int oldPeak = room.getPeakViewerCount() == null ? 0 : room.getPeakViewerCount();
        long oldLike = room.getLikeCount() == null ? 0L : room.getLikeCount();
        LocalDateTime startedAt = LocalDateTime.now();
        room.setStatus(LiveStatuses.ROOM_LIVE);
        room.setStartedAt(startedAt);
        room.setEndedAt(null);
        room.setViewerCount(0);
        room.setUpdatedAt(startedAt);
        updateById(room);
        presenceService.activateRoom(id, oldPeak);
        likeService.initRoom(id, oldLike);
        broadcaster.publishAfterCommit(LiveEventType.ROOM_STATUS, id,
                new RoomStatusPayload(LiveStatuses.ROOM_LIVE, startedAt, null));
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
        PresenceSnapshot snapshot = presenceService.snapshot(id);
        int oldPeak = room.getPeakViewerCount() == null ? 0 : room.getPeakViewerCount();
        long oldLike = room.getLikeCount() == null ? 0L : room.getLikeCount();
        long likeTotal = oldLike;
        try {
            likeTotal = Math.max(oldLike, likeService.forceFlush(id));
        } catch (RuntimeException ex) {
            log.warn("Failed to flush likes before ending room: id={}", id, ex);
        }
        LocalDateTime endedAt = LocalDateTime.now();
        room.setStatus(LiveStatuses.ROOM_ENDED);
        room.setEndedAt(endedAt);
        room.setUpdatedAt(endedAt);
        room.setViewerCount(0);
        room.setPeakViewerCount(Math.max(Math.max(oldPeak, snapshot.peak()), snapshot.online()));
        room.setLikeCount(likeTotal);
        updateById(room);
        presenceService.deactivateRoom(id);
        likeService.reset(id);
        broadcaster.publishAfterCommit(LiveEventType.ROOM_STATUS, id,
                new RoomStatusPayload(LiveStatuses.ROOM_ENDED, room.getStartedAt(), endedAt));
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
    public int view(Long roomId) {
        LiveRoom room = requireRoom(roomId);
        if (!LiveStatuses.ROOM_LIVE.equals(room.getStatus())) {
            return 0;
        }
        presenceService.ensureActiveRoom(roomId, room.getPeakViewerCount() == null ? 0 : room.getPeakViewerCount());
        return presenceService.online(roomId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public long like(Long roomId, String userId) {
        if (!StringUtils.hasText(userId)) {
            throw new IllegalArgumentException("userId is required");
        }
        LiveRoom room = requireRoom(roomId);
        if (!LiveStatuses.ROOM_LIVE.equals(room.getStatus())) {
            throw new BusinessException(409, HttpStatus.CONFLICT, "ROOM_NOT_LIVE");
        }
        int dbPeak = room.getPeakViewerCount() == null ? 0 : room.getPeakViewerCount();
        long dbLike = room.getLikeCount() == null ? 0L : room.getLikeCount();
        try {
            // 部署前已 LIVE 的房间（如种子房间）没有 active:rooms / like:total 基线：
            // 首次互动时补齐，避免点赞总数从 0 开始、回写任务永远扫不到该房间。
            presenceService.ensureActiveRoom(roomId, dbPeak);
            likeService.initRoomIfAbsent(roomId, dbLike);
            return likeService.like(roomId, userId);
        } catch (DataAccessException ex) {
            log.warn("Like redis path failed, falling back to database: roomId={}", roomId, ex);
            update(null, new LambdaUpdateWrapper<LiveRoom>()
                    .eq(LiveRoom::getId, roomId)
                    .setSql("like_count = COALESCE(like_count, 0) + 1"));
            LiveRoom latest = getById(roomId);
            return latest == null || latest.getLikeCount() == null ? 0L : latest.getLikeCount();
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void removeRoom(Long id) {
        requireRoom(id);
        presenceService.deactivateRoom(id);
        likeService.reset(id);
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
