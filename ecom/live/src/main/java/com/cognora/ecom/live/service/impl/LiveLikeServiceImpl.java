package com.cognora.ecom.live.service.impl;

import com.cognora.ecom.live.config.LiveProperties;
import com.cognora.ecom.live.realtime.LiveEventBroadcaster;
import com.cognora.ecom.live.realtime.LiveEventType;
import com.cognora.ecom.live.realtime.LiveMetrics;
import com.cognora.ecom.live.realtime.LiveRedisKeys;
import com.cognora.ecom.live.realtime.event.LikePayload;
import com.cognora.ecom.live.service.ILiveLikeService;
import com.cognora.ecom.live.service.ILiveRateLimiterService;
import com.cognora.platform.common.exception.BusinessException;
import com.cognora.platform.common.tenant.TenantContextHolder;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 点赞热 key 聚合实现。
 *
 * <p>每个房间维护 {@code base}（最近一次 Redis 总数）与 {@code pending}（本地未刷新增量）；
 * 返回值 = base + pending。批量 flush 使用 Lua {@code INCRBY}，失败时把增量加回 pending，
 * 不丢不重复。辅助 Redis 写（dirty set、广播节流）失败会被吞掉，避免本地已加 + 数据库回退双计。
 */
@Slf4j
@Service
public class LiveLikeServiceImpl implements ILiveLikeService {

    private static final String DIRTY_SET_KEY = LiveRedisKeys.likeDirty();

    private final StringRedisTemplate redisTemplate;
    private final DefaultRedisScript<Long> likeIncrScript;
    private final ILiveRateLimiterService rateLimiter;
    private final LiveEventBroadcaster broadcaster;
    private final LiveMetrics metrics;
    private final LiveProperties properties;
    private final ConcurrentHashMap<String, RoomCounter> counters = new ConcurrentHashMap<>();

    public LiveLikeServiceImpl(
            StringRedisTemplate redisTemplate,
            @Qualifier("likeIncrScript") DefaultRedisScript<Long> likeIncrScript,
            ILiveRateLimiterService rateLimiter,
            LiveEventBroadcaster broadcaster,
            LiveMetrics metrics,
            LiveProperties properties) {
        this.redisTemplate = redisTemplate;
        this.likeIncrScript = likeIncrScript;
        this.rateLimiter = rateLimiter;
        this.broadcaster = broadcaster;
        this.metrics = metrics;
        this.properties = properties;
    }

    @Override
    public long like(Long roomId, String userId) {
        if (!rateLimiter.checkLike(roomId, userId)) {
            throw new BusinessException(429, HttpStatus.TOO_MANY_REQUESTS, "LIKE_TOO_FAST");
        }
        String tenantId = TenantContextHolder.getRequiredTenantId().toString();
        RoomCounter counter = counterFor(tenantId, roomId);
        long pending = counter.pending.incrementAndGet();
        long total = counter.base.get() + pending;

        try {
            redisTemplate.opsForSet().add(DIRTY_SET_KEY, tenantId + ":" + roomId);
        } catch (DataAccessException ex) {
            log.warn("Failed to mark like dirty set: roomId={}", roomId, ex);
        }

        boolean broadcastAllowed = false;
        try {
            Boolean acquired = redisTemplate.opsForValue().setIfAbsent(
                    LiveRedisKeys.likeBcast(tenantId, roomId),
                    "1",
                    Duration.ofMillis(properties.getLike().getBroadcastThrottleMs()));
            broadcastAllowed = Boolean.TRUE.equals(acquired);
        } catch (DataAccessException ex) {
            log.warn("Failed to acquire like broadcast throttle: roomId={}", roomId, ex);
        }
        if (broadcastAllowed) {
            broadcaster.publish(LiveEventType.LIKE, roomId, new LikePayload(total));
        }
        return total;
    }

    @Override
    public long currentTotal(Long roomId) {
        String tenantId = TenantContextHolder.getRequiredTenantId().toString();
        RoomCounter counter = counters.get(key(tenantId, roomId));
        if (counter != null) {
            return counter.base.get() + counter.pending.get();
        }
        return readRedisTotal(tenantId, roomId);
    }

    @Override
    public void initRoom(Long roomId, long dbLikeCount) {
        String tenantId = TenantContextHolder.getRequiredTenantId().toString();
        long safeCount = Math.max(0L, dbLikeCount);
        counters.put(key(tenantId, roomId), new RoomCounter(tenantId, roomId, safeCount));
        try {
            redisTemplate.opsForValue().set(
                    LiveRedisKeys.likeTotal(tenantId, roomId),
                    String.valueOf(safeCount),
                    Duration.ofSeconds(properties.getPresence().getPeakTtlSeconds()));
            redisTemplate.opsForSet().remove(DIRTY_SET_KEY, tenantId + ":" + roomId);
        } catch (DataAccessException ex) {
            log.warn("Failed to initialize like total in redis: roomId={}", roomId, ex);
        }
    }

    @Override
    @Scheduled(fixedDelayString = "${cognora.live.like.batch-flush-interval-ms:200}")
    public void flushPending() {
        long startNanos = System.nanoTime();
        try {
            for (RoomCounter counter : counters.values()) {
                flushCounter(counter);
            }
        } finally {
            metrics.likeBatchFlush(Duration.ofNanos(System.nanoTime() - startNanos));
        }
    }

    @Override
    public long forceFlush(Long roomId) {
        String tenantId = TenantContextHolder.getRequiredTenantId().toString();
        RoomCounter counter = counters.get(key(tenantId, roomId));
        if (counter == null) {
            return readRedisTotal(tenantId, roomId);
        }
        flushCounter(counter);
        return counter.base.get() + counter.pending.get();
    }

    @Override
    public void reset(Long roomId) {
        String tenantId = TenantContextHolder.getRequiredTenantId().toString();
        String member = tenantId + ":" + roomId;
        counters.remove(member);
        try {
            redisTemplate.delete(List.of(
                    LiveRedisKeys.likeTotal(tenantId, roomId),
                    LiveRedisKeys.likeBcast(tenantId, roomId)));
            redisTemplate.opsForSet().remove(DIRTY_SET_KEY, member);
        } catch (DataAccessException ex) {
            log.warn("Failed to clear like keys in redis: roomId={}", roomId, ex);
        }
    }

    private RoomCounter counterFor(String tenantId, Long roomId) {
        return counters.computeIfAbsent(key(tenantId, roomId), k -> {
            long base = readRedisTotal(tenantId, roomId);
            return new RoomCounter(tenantId, roomId, base);
        });
    }

    private long readRedisTotal(String tenantId, Long roomId) {
        String raw = redisTemplate.opsForValue().get(LiveRedisKeys.likeTotal(tenantId, roomId));
        if (!StringUtils.hasText(raw)) {
            return 0L;
        }
        try {
            return Long.parseLong(raw);
        } catch (NumberFormatException ex) {
            log.warn("Invalid like total in redis: roomId={}, raw={}", roomId, raw);
            return 0L;
        }
    }

    private void flushCounter(RoomCounter counter) {
        long delta = counter.pending.getAndSet(0);
        if (delta <= 0) {
            return;
        }
        try {
            Long total = redisTemplate.execute(
                    likeIncrScript,
                    List.of(LiveRedisKeys.likeTotal(counter.tenantId, counter.roomId)),
                    String.valueOf(delta),
                    String.valueOf(properties.getPresence().getPeakTtlSeconds()));
            if (total == null) {
                counter.pending.addAndGet(delta);
                log.warn("Like flush returned no total: roomId={}, delta={}", counter.roomId, delta);
                return;
            }
            counter.base.set(total);
        } catch (DataAccessException ex) {
            counter.pending.addAndGet(delta);
            log.warn("Like flush failed, restored pending delta: roomId={}, delta={}",
                    counter.roomId, delta, ex);
        }
    }

    private static String key(String tenantId, Long roomId) {
        return tenantId + ":" + roomId;
    }

    private static final class RoomCounter {
        private final String tenantId;
        private final Long roomId;
        private final AtomicLong base;
        private final AtomicLong pending = new AtomicLong();

        private RoomCounter(String tenantId, Long roomId, long base) {
            this.tenantId = tenantId;
            this.roomId = roomId;
            this.base = new AtomicLong(base);
        }
    }
}
