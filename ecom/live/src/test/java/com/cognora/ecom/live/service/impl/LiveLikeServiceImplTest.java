package com.cognora.ecom.live.service.impl;

import com.cognora.ecom.live.config.LiveProperties;
import com.cognora.ecom.live.config.LiveRedisScriptsConfig;
import com.cognora.ecom.live.realtime.LiveEventBroadcaster;
import com.cognora.ecom.live.realtime.LiveEventType;
import com.cognora.ecom.live.realtime.LiveMetrics;
import com.cognora.ecom.live.realtime.event.LikePayload;
import com.cognora.ecom.live.service.ILiveRateLimiterService;
import com.cognora.platform.common.exception.BusinessException;
import com.cognora.platform.common.tenant.TenantContextHolder;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.SetOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.script.DefaultRedisScript;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LiveLikeServiceImplTest {

    private static final UUID TENANT = UUID.fromString("019a0aee-0000-7000-8000-000000000002");

    @Mock
    private StringRedisTemplate redis;
    @Mock
    private ValueOperations<String, String> valueOps;
    @Mock
    private SetOperations<String, String> setOps;
    @Mock
    private ILiveRateLimiterService rateLimiter;
    @Mock
    private LiveEventBroadcaster broadcaster;

    private LiveProperties properties;
    private DefaultRedisScript<Long> likeIncrScript;
    private LiveLikeServiceImpl service;

    @BeforeEach
    void setUp() {
        TenantContextHolder.setTenantId(TENANT);
        properties = new LiveProperties();
        likeIncrScript = new LiveRedisScriptsConfig().likeIncrScript();
        service = new LiveLikeServiceImpl(redis, likeIncrScript, rateLimiter, broadcaster,
                new LiveMetrics(new SimpleMeterRegistry()), properties);
        lenient().when(redis.opsForValue()).thenReturn(valueOps);
        lenient().when(redis.opsForSet()).thenReturn(setOps);
    }

    @AfterEach
    void tearDown() {
        TenantContextHolder.clear();
    }

    @Test
    void likeRejectsWhenRateLimited() {
        when(rateLimiter.checkLike(1L, "u1")).thenReturn(false);

        BusinessException ex = assertThrows(BusinessException.class, () -> service.like(1L, "u1"));

        assertEquals(429, ex.getCode());
        assertEquals("LIKE_TOO_FAST", ex.getMessage());
        verify(broadcaster, never()).publish(any(), any(), any());
    }

    @Test
    void likeIncrementsLocallyAndBroadcastsThrottled() {
        service.initRoom(1L, 100);
        when(rateLimiter.checkLike(1L, "u1")).thenReturn(true);
        when(valueOps.setIfAbsent(eq("live:like:bcast:" + TENANT + ":1"), eq("1"), any(Duration.class)))
                .thenReturn(true, false);

        assertEquals(101L, service.like(1L, "u1"));
        assertEquals(102L, service.like(1L, "u1"));

        verify(broadcaster).publish(eq(LiveEventType.LIKE), eq(1L), eq(new LikePayload(101)));
        verify(broadcaster, times(1)).publish(any(), any(), any());
    }

    @Test
    void flushPendingSendsDeltaAndRestoresOnFailure() {
        service.initRoom(1L, 100);
        when(rateLimiter.checkLike(1L, "u1")).thenReturn(true);
        when(valueOps.setIfAbsent(eq("live:like:bcast:" + TENANT + ":1"), eq("1"), any(Duration.class)))
                .thenReturn(false);
        service.like(1L, "u1");
        service.like(1L, "u1");
        assertEquals(102L, service.currentTotal(1L));

        String totalKey = "live:like:total:" + TENANT + ":1";
        when(redis.execute(eq(likeIncrScript), eq(List.of(totalKey)), eq("2"), eq("86400")))
                .thenThrow(new RedisConnectionFailureException("down"))
                .thenReturn(102L);

        service.flushPending();
        assertEquals(102L, service.currentTotal(1L));

        service.flushPending();
        assertEquals(102L, service.currentTotal(1L));
        verify(redis, times(2)).execute(eq(likeIncrScript), eq(List.of(totalKey)), eq("2"), eq("86400"));
    }

    @Test
    void forceFlushReturnsCurrentTotal() {
        service.initRoom(1L, 10);
        when(rateLimiter.checkLike(1L, "u1")).thenReturn(true);
        when(valueOps.setIfAbsent(eq("live:like:bcast:" + TENANT + ":1"), eq("1"), any(Duration.class)))
                .thenReturn(false);
        service.like(1L, "u1");
        String totalKey = "live:like:total:" + TENANT + ":1";
        when(redis.execute(eq(likeIncrScript), eq(List.of(totalKey)), eq("1"), eq("86400")))
                .thenReturn(11L);

        assertEquals(11L, service.forceFlush(1L));
    }

    @Test
    void currentTotalReadsRedisWhenNoLocalCounter() {
        when(valueOps.get("live:like:total:" + TENANT + ":1")).thenReturn("55");

        assertEquals(55L, service.currentTotal(1L));
    }

    @Test
    void currentTotalReturnsZeroWhenRedisMissing() {
        when(valueOps.get("live:like:total:" + TENANT + ":1")).thenReturn(null);

        assertEquals(0L, service.currentTotal(1L));
    }

    @Test
    void initRoomIfAbsentUsesRedisTotalWhenPresent() {
        when(valueOps.get("live:like:total:" + TENANT + ":1")).thenReturn("55");

        service.initRoomIfAbsent(1L, 8600L);

        assertEquals(55L, service.currentTotal(1L));
        verify(valueOps, never()).set(eq("live:like:total:" + TENANT + ":1"), anyString(), any(Duration.class));
    }

    @Test
    void initRoomIfAbsentInitialisesFromDbWhenRedisKeyMissing() {
        when(valueOps.get("live:like:total:" + TENANT + ":1")).thenReturn(null);

        service.initRoomIfAbsent(1L, 8600L);

        verify(valueOps).set(eq("live:like:total:" + TENANT + ":1"), eq("8600"), any(Duration.class));
        assertEquals(8600L, service.currentTotal(1L));

        when(rateLimiter.checkLike(1L, "u1")).thenReturn(true);
        when(valueOps.setIfAbsent(eq("live:like:bcast:" + TENANT + ":1"), eq("1"), any(Duration.class)))
                .thenReturn(false);
        assertEquals(8601L, service.like(1L, "u1"));
    }

    @Test
    void initRoomIfAbsentPropagatesRedisFailureForDbFallback() {
        when(valueOps.get("live:like:total:" + TENANT + ":1"))
                .thenThrow(new RedisConnectionFailureException("down"));

        assertThrows(RedisConnectionFailureException.class, () -> service.initRoomIfAbsent(1L, 8600L));
    }
}
