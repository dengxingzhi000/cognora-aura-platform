package com.cognora.ecom.live.service.impl;

import com.cognora.ecom.live.config.LiveProperties;
import com.cognora.ecom.live.domain.vo.PresenceSnapshot;
import com.cognora.ecom.live.realtime.LiveRedisKeys;
import com.cognora.ecom.live.service.ILivePresenceService;
import com.cognora.platform.common.tenant.TenantContextHolder;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.util.List;
import java.util.Set;

/**
 * 在线人数 presence 实现。读取时以 ZSET 中的节点计数求和，并清理心跳已过期的节点。
 */
@RequiredArgsConstructor
@Slf4j
@Service
public class LivePresenceServiceImpl implements ILivePresenceService {

    private static final int ONLINE_TTL_SECONDS = 3600;

    private final StringRedisTemplate redisTemplate;
    private final LiveProperties properties;

    @Override
    public PresenceSnapshot snapshot(Long roomId) {
        String tenantId = TenantContextHolder.getRequiredTenantId().toString();
        String presenceKey = LiveRedisKeys.presence(tenantId, roomId);
        try {
            Set<String> nodes = redisTemplate.opsForZSet().range(presenceKey, 0, -1);
            long online = 0L;
            if (nodes != null) {
                for (String node : nodes) {
                    Boolean alive = redisTemplate.hasKey(
                            LiveRedisKeys.presenceBeat(tenantId, roomId, node));
                    if (!Boolean.TRUE.equals(alive)) {
                        redisTemplate.opsForZSet().remove(presenceKey, node);
                        continue;
                    }
                    Double score = redisTemplate.opsForZSet().score(presenceKey, node);
                    if (score != null) {
                        online += score.longValue();
                    }
                }
            }
            int onlineInt = (int) Math.min(Integer.MAX_VALUE, Math.max(0L, online));
            int storedPeak = parseInt(
                    redisTemplate.opsForValue().get(LiveRedisKeys.peak(tenantId, roomId)));
            int peak = Math.max(onlineInt, storedPeak);
            return new PresenceSnapshot(onlineInt, peak, false);
        } catch (DataAccessException ex) {
            log.warn("Presence snapshot degraded (redis unavailable): roomId={}", roomId, ex);
            return new PresenceSnapshot(0, 0, true);
        }
    }

    @Override
    public int online(Long roomId) {
        return snapshot(roomId).online();
    }

    @Override
    public void activateRoom(Long roomId, int dbPeak) {
        String tenantId = TenantContextHolder.getRequiredTenantId().toString();
        int safePeak = Math.max(0, dbPeak);
        try {
            redisTemplate.opsForValue().set(
                    LiveRedisKeys.peak(tenantId, roomId),
                    String.valueOf(safePeak),
                    Duration.ofSeconds(properties.getPresence().getPeakTtlSeconds()));
            redisTemplate.opsForValue().set(
                    LiveRedisKeys.online(tenantId, roomId),
                    "0",
                    Duration.ofSeconds(ONLINE_TTL_SECONDS));
            redisTemplate.delete(LiveRedisKeys.presence(tenantId, roomId));
            redisTemplate.opsForSet().add(LiveRedisKeys.activeRooms(), tenantId + ":" + roomId);
        } catch (DataAccessException ex) {
            log.warn("Failed to activate presence in redis: roomId={}", roomId, ex);
        }
    }

    @Override
    public void ensureActiveRoom(Long roomId, int dbPeak) {
        String tenantId = TenantContextHolder.getRequiredTenantId().toString();
        int safePeak = Math.max(0, dbPeak);
        try {
            redisTemplate.opsForSet().add(LiveRedisKeys.activeRooms(), tenantId + ":" + roomId);
            redisTemplate.opsForValue().setIfAbsent(
                    LiveRedisKeys.peak(tenantId, roomId),
                    String.valueOf(safePeak),
                    Duration.ofSeconds(properties.getPresence().getPeakTtlSeconds()));
            redisTemplate.opsForValue().setIfAbsent(
                    LiveRedisKeys.online(tenantId, roomId),
                    "0",
                    Duration.ofSeconds(ONLINE_TTL_SECONDS));
        } catch (DataAccessException ex) {
            log.warn("Failed to ensure presence room active: roomId={}", roomId, ex);
        }
    }

    @Override
    public void deactivateRoom(Long roomId) {
        String tenantId = TenantContextHolder.getRequiredTenantId().toString();
        String presenceKey = LiveRedisKeys.presence(tenantId, roomId);
        try {
            Set<String> nodes = redisTemplate.opsForZSet().range(presenceKey, 0, -1);
            redisTemplate.delete(List.of(
                    presenceKey,
                    LiveRedisKeys.online(tenantId, roomId)));
            if (nodes != null) {
                for (String node : nodes) {
                    redisTemplate.delete(LiveRedisKeys.presenceBeat(tenantId, roomId, node));
                }
            }
            redisTemplate.opsForSet().remove(
                    LiveRedisKeys.activeRooms(), tenantId + ":" + roomId);
        } catch (DataAccessException ex) {
            log.warn("Failed to clear presence in redis: roomId={}", roomId, ex);
        }
    }

    private static int parseInt(String raw) {
        if (!StringUtils.hasText(raw)) {
            return 0;
        }
        try {
            return Math.max(0, Integer.parseInt(raw));
        } catch (NumberFormatException ex) {
            return 0;
        }
    }
}
