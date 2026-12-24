package com.cognora.ecom.live.service.impl;

import com.cognora.ecom.live.config.LiveProperties;
import com.cognora.ecom.live.config.LiveRedisScriptsConfig;
import com.cognora.ecom.live.realtime.LiveMetrics;
import com.cognora.ecom.live.service.ILiveRateLimiterService.ChatDecision;
import com.cognora.platform.common.tenant.TenantContextHolder;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LiveRateLimiterServiceImplTest {

    private static final UUID TENANT = UUID.fromString("019a0aee-0000-7000-8000-000000000002");

    @Mock
    private StringRedisTemplate redis;
    private SimpleMeterRegistry meterRegistry;
    private LiveProperties properties;
    private DefaultRedisScript<Long> chatScript;
    private DefaultRedisScript<Long> likeScript;
    private LiveRateLimiterServiceImpl service;

    @BeforeEach
    void setUp() {
        TenantContextHolder.setTenantId(TENANT);
        meterRegistry = new SimpleMeterRegistry();
        properties = new LiveProperties();
        LiveRedisScriptsConfig scripts = new LiveRedisScriptsConfig();
        chatScript = scripts.chatRateLimitScript();
        likeScript = scripts.likeRateLimitScript();
        service = new LiveRateLimiterServiceImpl(redis, chatScript, likeScript, properties,
                new LiveMetrics(meterRegistry));
    }

    @AfterEach
    void tearDown() {
        TenantContextHolder.clear();
    }

    @Test
    void chatAllowedWhenLuaReturnsOne() {
        when(redis.execute(eq(chatScript),
                eq(List.of("live:chat:last:" + TENANT + ":1:u1", "live:chat:rate:" + TENANT + ":1:u1")),
                eq("2000"), eq("20"), eq("60000"))).thenReturn(1L);

        assertEquals(ChatDecision.ALLOWED, service.checkChat(1L, "u1"));
    }

    @Test
    void chatMapsMinusOneToRateLimitedAndMinusTwoToTooFast() {
        when(redis.execute(eq(chatScript),
                eq(List.of("live:chat:last:" + TENANT + ":1:u1", "live:chat:rate:" + TENANT + ":1:u1")),
                eq("2000"), eq("20"), eq("60000"))).thenReturn(-1L);
        assertEquals(ChatDecision.RATE_LIMITED, service.checkChat(1L, "u1"));

        when(redis.execute(eq(chatScript),
                eq(List.of("live:chat:last:" + TENANT + ":1:u1", "live:chat:rate:" + TENANT + ":1:u1")),
                eq("2000"), eq("20"), eq("60000"))).thenReturn(-2L);
        assertEquals(ChatDecision.TOO_FAST, service.checkChat(1L, "u1"));
        assertEquals(2.0, meterRegistry.counter("live.ratelimit.rejected", "type", "chat").count());
    }

    @Test
    void likeRejectedWhenLuaReturnsMinusOne() {
        when(redis.execute(eq(likeScript),
                eq(List.of("live:like:rate:" + TENANT + ":1:u1")),
                eq("30"), eq("60000"))).thenReturn(-1L);

        assertFalse(service.checkLike(1L, "u1"));
        assertEquals(1.0, meterRegistry.counter("live.ratelimit.rejected", "type", "like").count());
    }

    @Test
    void likeAllowedWhenLuaReturnsCount() {
        when(redis.execute(eq(likeScript),
                eq(List.of("live:like:rate:" + TENANT + ":1:u1")),
                eq("30"), eq("60000"))).thenReturn(1L);

        assertTrue(service.checkLike(1L, "u1"));
    }

    @Test
    void redisFailureFailsOpenAndCountsDegraded() {
        when(redis.execute(any(DefaultRedisScript.class), anyList(), any(), any(), any()))
                .thenThrow(new RedisConnectionFailureException("down"));
        when(redis.execute(any(DefaultRedisScript.class), anyList(), any(), any()))
                .thenThrow(new RedisConnectionFailureException("down"));

        assertEquals(ChatDecision.ALLOWED, service.checkChat(1L, "u1"));
        assertTrue(service.checkLike(1L, "u1"));
        assertEquals(2.0, meterRegistry.counter("live.ratelimit.degraded").count());
    }
}
