package com.cognora.ecom.live.realtime;

import com.cognora.ecom.live.config.LiveProperties;
import com.cognora.ecom.live.domain.vo.PresenceSnapshot;
import com.cognora.ecom.live.mapper.LiveRoomMapper;
import com.cognora.ecom.live.realtime.event.ViewerCountPayload;
import com.cognora.ecom.live.service.ILiveLikeService;
import com.cognora.ecom.live.service.ILivePresenceService;
import com.cognora.platform.common.tenant.TenantContextHolder;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.SetOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LivePresenceFlushTaskTest {

    private static final UUID TENANT = UUID.fromString("019a0aee-0000-7000-8000-000000000002");

    @Mock
    private StringRedisTemplate redis;
    @Mock
    private ValueOperations<String, String> valueOps;
    @Mock
    private SetOperations<String, String> setOps;
    @Mock
    private ILivePresenceService presenceService;
    @Mock
    private ILiveLikeService likeService;
    @Mock
    private LiveRoomMapper roomMapper;
    @Mock
    private LiveEventBroadcaster broadcaster;

    private LivePresenceFlushTask task;

    @BeforeEach
    void setUp() {
        task = new LivePresenceFlushTask(redis, presenceService, likeService, roomMapper, broadcaster,
                new LiveProperties(), new LiveMetrics(new SimpleMeterRegistry()));
        lenient().when(redis.opsForValue()).thenReturn(valueOps);
        lenient().when(redis.opsForSet()).thenReturn(setOps);
    }

    @AfterEach
    void tearDown() {
        TenantContextHolder.clear();
    }

    @Test
    void skipsWhenLockNotAcquired() {
        when(valueOps.setIfAbsent(eq("live:flush:lock"), anyString(), any(Duration.class)))
                .thenReturn(false);

        task.flush();

        verify(setOps, never()).members(anyString());
        verify(presenceService, never()).snapshot(any());
    }

    @Test
    void updatesDbAndPublishesWhenOnlineChanged() {
        when(valueOps.setIfAbsent(eq("live:flush:lock"), anyString(), any(Duration.class)))
                .thenReturn(true);
        when(setOps.members("live:active:rooms")).thenReturn(Set.of(TENANT + ":1"));
        when(presenceService.snapshot(1L)).thenReturn(new PresenceSnapshot(10, 12, false));
        when(valueOps.get("live:online:" + TENANT + ":1")).thenReturn(null);
        when(valueOps.setIfAbsent(eq("live:viewer:bcast:" + TENANT + ":1"), eq("1"), any(Duration.class)))
                .thenReturn(true);
        when(likeService.currentTotal(1L)).thenReturn(7L);

        task.flush();

        verify(valueOps).set("live:peak:" + TENANT + ":1", "12", Duration.ofSeconds(86400));
        verify(valueOps).set("live:online:" + TENANT + ":1", "10", Duration.ofSeconds(3600));
        verify(broadcaster).publish(eq(LiveEventType.VIEWER_COUNT), eq(1L),
                eq(new ViewerCountPayload(10, 12)));
        verify(roomMapper, times(2)).update(any(), any());
        assertNull(TenantContextHolder.getTenantId());
    }

    @Test
    void doesNotBroadcastWhenThrottled() {
        when(valueOps.setIfAbsent(eq("live:flush:lock"), anyString(), any(Duration.class)))
                .thenReturn(true);
        when(setOps.members("live:active:rooms")).thenReturn(Set.of(TENANT + ":1"));
        when(presenceService.snapshot(1L)).thenReturn(new PresenceSnapshot(10, 12, false));
        when(valueOps.get("live:online:" + TENANT + ":1")).thenReturn(null);
        when(valueOps.setIfAbsent(eq("live:viewer:bcast:" + TENANT + ":1"), eq("1"), any(Duration.class)))
                .thenReturn(false);
        when(likeService.currentTotal(1L)).thenReturn(7L);

        task.flush();

        verify(broadcaster, never()).publish(any(), any(), any());
        verify(valueOps, never()).set(eq("live:online:" + TENANT + ":1"), anyString(), any(Duration.class));
    }
}
