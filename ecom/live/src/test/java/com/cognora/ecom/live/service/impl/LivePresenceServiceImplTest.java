package com.cognora.ecom.live.service.impl;

import com.cognora.ecom.live.config.LiveProperties;
import com.cognora.ecom.live.domain.vo.PresenceSnapshot;
import com.cognora.platform.common.tenant.TenantContextHolder;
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
import org.springframework.data.redis.core.ZSetOperations;

import java.time.Duration;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LivePresenceServiceImplTest {

    private static final UUID TENANT = UUID.fromString("019a0aee-0000-7000-8000-000000000002");

    @Mock
    private StringRedisTemplate redis;
    @Mock
    private ZSetOperations<String, String> zSetOps;
    @Mock
    private ValueOperations<String, String> valueOps;
    @Mock
    private SetOperations<String, String> setOps;

    private LiveProperties properties;
    private LivePresenceServiceImpl service;

    @BeforeEach
    void setUp() {
        TenantContextHolder.setTenantId(TENANT);
        properties = new LiveProperties();
        service = new LivePresenceServiceImpl(redis, properties);
        lenient().when(redis.opsForZSet()).thenReturn(zSetOps);
        lenient().when(redis.opsForValue()).thenReturn(valueOps);
        lenient().when(redis.opsForSet()).thenReturn(setOps);
    }

    @AfterEach
    void tearDown() {
        TenantContextHolder.clear();
    }

    @Test
    void snapshotSumsLiveNodesAndPrunesExpired() {
        String presenceKey = "live:presence:" + TENANT + ":1";
        when(zSetOps.range(presenceKey, 0, -1))
                .thenReturn(new LinkedHashSet<>(List.of("node-a", "node-b")));
        when(zSetOps.score(presenceKey, "node-a")).thenReturn(5.0);
        when(redis.hasKey("live:presence:beat:" + TENANT + ":1:node-a")).thenReturn(true);
        when(redis.hasKey("live:presence:beat:" + TENANT + ":1:node-b")).thenReturn(false);
        when(valueOps.get("live:peak:" + TENANT + ":1")).thenReturn("7");

        PresenceSnapshot snapshot = service.snapshot(1L);

        assertEquals(new PresenceSnapshot(5, 7, false), snapshot);
        verify(zSetOps).remove(presenceKey, "node-b");
    }

    @Test
    void snapshotReturnsDegradedOnRedisFailure() {
        when(zSetOps.range("live:presence:" + TENANT + ":1", 0, -1))
                .thenThrow(new RedisConnectionFailureException("down"));

        assertEquals(new PresenceSnapshot(0, 0, true), service.snapshot(1L));
        assertEquals(0, service.online(1L));
    }

    @Test
    void activateRoomSetsPeakAndClearsPresence() {
        service.activateRoom(1L, 12);

        verify(valueOps).set("live:peak:" + TENANT + ":1", "12", Duration.ofSeconds(86400));
        verify(valueOps).set("live:online:" + TENANT + ":1", "0", Duration.ofSeconds(3600));
        verify(redis).delete("live:presence:" + TENANT + ":1");
        verify(setOps).add("live:active:rooms", TENANT + ":1");
    }

    @Test
    void ensureActiveRoomAddsActiveAndOnlyFillsMissingKeys() {
        service.ensureActiveRoom(1L, 12);

        verify(setOps).add("live:active:rooms", TENANT + ":1");
        verify(valueOps).setIfAbsent("live:peak:" + TENANT + ":1", "12", Duration.ofSeconds(86400));
        verify(valueOps).setIfAbsent("live:online:" + TENANT + ":1", "0", Duration.ofSeconds(3600));
        verify(redis, never()).delete(anyString());
    }
}
