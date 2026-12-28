package com.cognora.ecom.live.service.impl;

import com.cognora.ecom.live.config.LiveProperties;
import com.cognora.ecom.live.realtime.LiveMetrics;
import com.cognora.ecom.live.realtime.LiveRedisKeys;
import com.cognora.ecom.live.service.ILiveRateLimiterService;
import com.cognora.platform.common.tenant.TenantContextHolder;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Redis Lua 限流实现。Redis 不可用时 fail-open（放行并记录 degraded 指标），
 * 敏感词仍由 {@code LiveModerationServiceImpl} 强制执行。
 */
@Slf4j
@Service
public class LiveRateLimiterServiceImpl implements ILiveRateLimiterService {

    private static final String ONE_MINUTE_MS = "60000";

    private final StringRedisTemplate redisTemplate;
    private final DefaultRedisScript<Long> chatRateLimitScript;
    private final DefaultRedisScript<Long> likeRateLimitScript;
    private final LiveProperties properties;
    private final LiveMetrics metrics;

    public LiveRateLimiterServiceImpl(
            StringRedisTemplate redisTemplate,
            @Qualifier("chatRateLimitScript") DefaultRedisScript<Long> chatRateLimitScript,
            @Qualifier("likeRateLimitScript") DefaultRedisScript<Long> likeRateLimitScript,
            LiveProperties properties,
            LiveMetrics metrics) {
        this.redisTemplate = redisTemplate;
        this.chatRateLimitScript = chatRateLimitScript;
        this.likeRateLimitScript = likeRateLimitScript;
        this.properties = properties;
        this.metrics = metrics;
    }

    @Override
    public ChatDecision checkChat(Long roomId, String userId) {
        String tenantId = TenantContextHolder.getRequiredTenantId().toString();
        List<String> keys = List.of(
                LiveRedisKeys.chatLast(tenantId, roomId, userId),
                LiveRedisKeys.chatRate(tenantId, roomId, userId));
        try {
            Long result = redisTemplate.execute(
                    chatRateLimitScript,
                    keys,
                    String.valueOf(properties.getChat().getMinIntervalMs()),
                    String.valueOf(properties.getChat().getMaxPerMinute()),
                    ONE_MINUTE_MS);
            if (result == null || result == 1L) {
                return ChatDecision.ALLOWED;
            }
            if (result == -1L) {
                metrics.rateLimitRejected("chat");
                return ChatDecision.RATE_LIMITED;
            }
            if (result == -2L) {
                metrics.rateLimitRejected("chat");
                return ChatDecision.TOO_FAST;
            }
            return ChatDecision.ALLOWED;
        } catch (DataAccessException ex) {
            metrics.rateLimitDegraded();
            log.warn("Chat rate limit degraded (redis unavailable): roomId={}, userId={}", roomId, sanitizeForLog(userId), ex);
            return ChatDecision.ALLOWED;
        }
    }

    @Override
    public boolean checkLike(Long roomId, String userId) {
        String tenantId = TenantContextHolder.getRequiredTenantId().toString();
        List<String> keys = List.of(LiveRedisKeys.likeRate(tenantId, roomId, userId));
        try {
            Long result = redisTemplate.execute(
                    likeRateLimitScript,
                    keys,
                    String.valueOf(properties.getLike().getMaxPerMinute()),
                    ONE_MINUTE_MS);
            if (result == null) {
                return true;
            }
            if (result == -1L) {
                metrics.rateLimitRejected("like");
                return false;
            }
            return true;
        } catch (DataAccessException ex) {
            metrics.rateLimitDegraded();
            log.warn("Like rate limit degraded (redis unavailable): roomId={}, userId={}", roomId, sanitizeForLog(userId), ex);
            return true;
        }
    }

    private String sanitizeForLog(String value) {
        if (value == null) {
            return null;
        }
        return value
                .replace('\n', '_')
                .replace('\r', '_')
                .replace('\t', '_')
                .replaceAll("\\p{Cntrl}", "");
    }
}
