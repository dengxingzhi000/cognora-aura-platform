package com.cognora.ecom.live.realtime;

import com.cognora.ecom.live.realtime.event.LikePayload;
import com.cognora.ecom.live.realtime.event.ProductPinPayload;
import com.cognora.ecom.live.realtime.event.RoomStatusPayload;
import com.cognora.platform.common.tenant.TenantContextHolder;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.cfg.DateTimeFeature;
import tools.jackson.databind.json.JsonMapper;

import java.time.LocalDateTime;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LiveEventBroadcasterTest {

    private static final UUID TENANT = UUID.fromString("019a0aee-0000-7000-8000-000000000002");

    @Mock
    private StringRedisTemplate redis;
    private final ObjectMapper objectMapper = JsonMapper.builder()
            .disable(DateTimeFeature.WRITE_DATES_AS_TIMESTAMPS)
            .build();
    private SimpleMeterRegistry meterRegistry;
    private LiveEventBroadcaster broadcaster;

    @BeforeEach
    void setUp() {
        TenantContextHolder.setTenantId(TENANT);
        meterRegistry = new SimpleMeterRegistry();
        broadcaster = new LiveEventBroadcaster(redis, objectMapper, new LiveMetrics(meterRegistry));
    }

    @AfterEach
    void tearDown() {
        TenantContextHolder.clear();
    }

    @Test
    void publishSendsEventJsonToTenantRoomChannel() {
        broadcaster.publish(LiveEventType.LIKE, 42L, new LikePayload(7));

        ArgumentCaptor<String> json = ArgumentCaptor.forClass(String.class);
        verify(redis).convertAndSend(eq("live:events:" + TENANT + ":42"), json.capture());
        assertTrue(json.getValue().contains("\"type\":\"LIKE\""));
        assertTrue(json.getValue().contains("\"tenantId\":\"" + TENANT + "\""));
        assertTrue(json.getValue().contains("\"payload\":{\"total\":7}"));
        assertTrue(json.getValue().contains("\"roomId\":42"));
        assertTrue(json.getValue().contains("\"occurredAt\":\""));
    }

    @Test
    void productPinPayloadSerialisesSnowflakeIdsAsStrings() {
        broadcaster.publish(LiveEventType.PRODUCT_PIN, 7L, new ProductPinPayload(5L, 9L, true));

        ArgumentCaptor<String> json = ArgumentCaptor.forClass(String.class);
        verify(redis).convertAndSend(eq("live:events:" + TENANT + ":7"), json.capture());
        assertTrue(json.getValue().contains("\"linkId\":\"5\""));
        assertTrue(json.getValue().contains("\"productId\":\"9\""));
        assertTrue(json.getValue().contains("\"pinned\":true"));
    }

    @Test
    void publishSwallowsRedisFailureAndCountsFailureMetric() {
        when(redis.convertAndSend(anyString(), anyString()))
                .thenThrow(new RedisConnectionFailureException("down"));

        assertDoesNotThrow(() -> broadcaster.publish(LiveEventType.LIKE, 42L, new LikePayload(1)));

        org.junit.jupiter.api.Assertions.assertEquals(
                1.0, meterRegistry.counter("live.events.publish.failures").count());
    }

    @Test
    void publishAfterCommitWaitsForCommit() throws Exception {
        TransactionSynchronizationManager.initSynchronization();
        try {
            broadcaster.publishAfterCommit(LiveEventType.ROOM_STATUS, 1L,
                    new RoomStatusPayload("LIVE", LocalDateTime.now(), null));
            verify(redis, never()).convertAndSend(anyString(), anyString());
            TransactionSynchronizationManager.getSynchronizations()
                    .forEach(TransactionSynchronization::afterCommit);
            verify(redis).convertAndSend(eq("live:events:" + TENANT + ":1"), anyString());
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void publishAfterCommitSkipsRolledBackTransaction() {
        TransactionSynchronizationManager.initSynchronization();
        try {
            broadcaster.publishAfterCommit(LiveEventType.ROOM_STATUS, 1L,
                    new RoomStatusPayload("LIVE", LocalDateTime.now(), null));
            TransactionSynchronizationManager.getSynchronizations()
                    .forEach(s -> s.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK));
            verify(redis, never()).convertAndSend(anyString(), anyString());
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }
}
