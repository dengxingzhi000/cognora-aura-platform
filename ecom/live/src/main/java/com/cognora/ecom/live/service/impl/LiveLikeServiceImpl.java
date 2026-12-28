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
 * <p>每个房间维护 {@code current}（本地近似总数，只增）与 {@code pending}（本地未刷新增量）：
 * <ul>
 *   <li>{@code like}：先递增 {@code current} 再递增 {@code pending}，返回 {@code current}；
 *       这样即使 flush 在两次递增之间执行，也不会把同一次点赞在返回值和 Redis 总数里重复计算。</li>
 *   <li>{@code flushPending}：取走 pending 批量执行 Lua {@code INCRBY}，成功后用
 *       {@code current = max(current, redisTotal)} 合并其它实例的进度；失败则把增量加回 pending。</li>
 *   <li>辅助 Redis 写（节流、dirty 标记）失败只告警；只有读基线失败才让调用方回退数据库，
 *       避免本地已加 + DB 回退双计。</li>
 * </ul>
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
        // 顺序很重要：先 current 后 pending。flush 若在两者之间取走 pending 不会包含本次；
        // 本次已计入 current，下一次 flush 会补上 pending，不会漏也不会重复。
        long total = counter.current.incrementAndGet();
        counter.pending.incrementAndGet();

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
            return counter.current.get();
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
    public void initRoomIfAbsent(Long roomId, long dbLikeCount) {
        String tenantId = TenantContextHolder.getRequiredTenantId().toString();
        String mapKey = key(tenantId, roomId);
        if (counters.containsKey(mapKey)) {
            return;
        }
        String totalKey = LiveRedisKeys.likeTotal(tenantId, roomId);
        // 读失败（Redis 不可用）直接抛给调用方走数据库回退；这里不吞异常。
        String raw = redisTemplate.opsForValue().get(totalKey);
        long base;
        if (StringUtils.hasText(raw)) {
            base = parseTotal(raw, roomId);
        } else {
            base = Math.max(0L, dbLikeCount);
            redisTemplate.opsForValue().set(
                    totalKey,
                    String.valueOf(base),
                    Duration.ofSeconds(properties.getPresence().getPeakTtlSeconds()));
        }
        counters.putIfAbsent(mapKey, new RoomCounter(tenantId, roomId, base));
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
        return counter.current.get();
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
        return parseTotal(raw, roomId);
    }

    private static long parseTotal(String raw, Long roomId) {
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
            counter.current.accumulateAndGet(total, Math::max);
            try {
                redisTemplate.opsForSet().add(DIRTY_SET_KEY, counter.tenantId + ":" + counter.roomId);
            } catch (DataAccessException ex) {
                log.warn("Failed to mark like dirty set: roomId={}", counter.roomId, ex);
            }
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
        private final AtomicLong current;
        private final AtomicLong pending = new AtomicLong();

        private RoomCounter(String tenantId, Long roomId, long current) {
            this.tenantId = tenantId;
            this.roomId = roomId;
            this.current = new AtomicLong(current);
        }
    }
}
