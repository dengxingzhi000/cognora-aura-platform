package com.cognora.ecom.live.realtime;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.cognora.ecom.live.config.LiveProperties;
import com.cognora.ecom.live.domain.LiveStatuses;
import com.cognora.ecom.live.domain.entity.LiveRoom;
import com.cognora.ecom.live.domain.vo.PresenceSnapshot;
import com.cognora.ecom.live.mapper.LiveRoomMapper;
import com.cognora.ecom.live.realtime.event.ViewerCountPayload;
import com.cognora.ecom.live.service.ILiveLikeService;
import com.cognora.ecom.live.service.ILivePresenceService;
import com.cognora.platform.common.tenant.TenantContextHolder;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.util.Set;
import java.util.UUID;

/**
 * 在线人数回写任务：每 30 秒把活跃房间的在线/峰值/点赞写回 {@code live_room}，
 * 并在在线数变化且节流允许时发布 {@code VIEWER_COUNT} 事件。
 *
 * <p>多实例通过 {@code live:flush:lock} 互斥。Redis 不可用时跳过；单个房间失败不影响其他房间。
 */
@RequiredArgsConstructor
@Slf4j
@Component
public class LivePresenceFlushTask {

    private static final int ONLINE_TTL_SECONDS = 3600;

    private final StringRedisTemplate redisTemplate;
    private final ILivePresenceService presenceService;
    private final ILiveLikeService likeService;
    private final LiveRoomMapper roomMapper;
    private final LiveEventBroadcaster broadcaster;
    private final LiveProperties properties;
    private final LiveMetrics metrics;
    private final String instanceId = UUID.randomUUID().toString();

    @Scheduled(fixedDelayString = "${cognora.live.presence.flush-interval-ms:30000}")
    public void flush() {
        long startNanos = System.nanoTime();
        try {
            Boolean acquired;
            try {
                acquired = redisTemplate.opsForValue().setIfAbsent(
                        LiveRedisKeys.flushLock(),
                        instanceId,
                        Duration.ofMillis(properties.getPresence().getFlushLockMs()));
            } catch (DataAccessException ex) {
                log.warn("Presence flush skipped: redis unavailable", ex);
                return;
            }
            if (!Boolean.TRUE.equals(acquired)) {
                return;
            }
            Set<String> members;
            try {
                members = redisTemplate.opsForSet().members(LiveRedisKeys.activeRooms());
            } catch (DataAccessException ex) {
                log.warn("Presence flush skipped: cannot read active rooms", ex);
                return;
            }
            if (members == null) {
                return;
            }
            for (String member : members) {
                flushMember(member);
            }
        } finally {
            metrics.presenceFlush(Duration.ofNanos(System.nanoTime() - startNanos));
        }
    }

    private void flushMember(String member) {
        if (!StringUtils.hasText(member)) {
            return;
        }
        String[] parts = member.split(":", 2);
        if (parts.length != 2) {
            log.warn("Ignoring invalid active room member: {}", member);
            return;
        }
        UUID tenantId;
        Long roomId;
        try {
            tenantId = UUID.fromString(parts[0]);
            roomId = Long.parseLong(parts[1]);
        } catch (RuntimeException ex) {
            log.warn("Ignoring invalid active room member: {}", member);
            return;
        }
        TenantContextHolder.setTenantId(tenantId);
        try {
            flushRoom(tenantId.toString(), roomId);
        } catch (RuntimeException ex) {
            log.warn("Presence flush failed for room: tenantId={}, roomId={}", tenantId, roomId, ex);
        } finally {
            TenantContextHolder.clear();
        }
    }

    private void flushRoom(String tenantId, Long roomId) {
        PresenceSnapshot snapshot = presenceService.snapshot(roomId);
        if (snapshot.degraded()) {
            return;
        }
        int online = snapshot.online();
        int peak = Math.max(snapshot.peak(), online);

        try {
            redisTemplate.opsForValue().set(
                    LiveRedisKeys.peak(tenantId, roomId),
                    String.valueOf(peak),
                    Duration.ofSeconds(properties.getPresence().getPeakTtlSeconds()));
        } catch (DataAccessException ex) {
            log.warn("Failed to update presence peak in redis: roomId={}", roomId, ex);
        }

        try {
            roomMapper.update(null, new LambdaUpdateWrapper<LiveRoom>()
                    .eq(LiveRoom::getId, roomId)
                    .eq(LiveRoom::getStatus, LiveStatuses.ROOM_LIVE)
                    .setSql("viewer_count = " + online)
                    .setSql("peak_viewer_count = GREATEST(COALESCE(peak_viewer_count, 0), " + peak + ")"));
        } catch (RuntimeException ex) {
            log.warn("Failed to write viewer counts to database: roomId={}", roomId, ex);
        }

        try {
            String onlineKey = LiveRedisKeys.online(tenantId, roomId);
            String prevRaw = redisTemplate.opsForValue().get(onlineKey);
            Integer prev = parseOnline(prevRaw);
            if (prev == null || prev != online) {
                Boolean throttled = redisTemplate.opsForValue().setIfAbsent(
                        LiveRedisKeys.viewerBcast(tenantId, roomId),
                        "1",
                        Duration.ofMillis(properties.getPresence().getOnlineBroadcastThrottleMs()));
                if (Boolean.TRUE.equals(throttled)) {
                    // 只有广播成功时才推进 live:online；被节流时不更新，下次 flush 仍能检测到变化并补发。
                    redisTemplate.opsForValue().set(
                            onlineKey,
                            String.valueOf(online),
                            Duration.ofSeconds(ONLINE_TTL_SECONDS));
                    broadcaster.publish(
                            LiveEventType.VIEWER_COUNT,
                            roomId,
                            new ViewerCountPayload(online, peak));
                }
            }
        } catch (DataAccessException ex) {
            log.warn("Failed to publish viewer count: roomId={}", roomId, ex);
        }

        try {
            long likeTotal = likeService.currentTotal(roomId);
            roomMapper.update(null, new LambdaUpdateWrapper<LiveRoom>()
                    .eq(LiveRoom::getId, roomId)
                    .setSql("like_count = GREATEST(COALESCE(like_count, 0), " + likeTotal + ")"));
            redisTemplate.opsForSet().remove(LiveRedisKeys.likeDirty(), tenantId + ":" + roomId);
        } catch (RuntimeException ex) {
            log.warn("Failed to write like count to database: roomId={}", roomId, ex);
        }
    }

    private static Integer parseOnline(String raw) {
        if (!StringUtils.hasText(raw)) {
            return null;
        }
        try {
            return Integer.parseInt(raw);
        } catch (NumberFormatException ex) {
            return null;
        }
    }
}
