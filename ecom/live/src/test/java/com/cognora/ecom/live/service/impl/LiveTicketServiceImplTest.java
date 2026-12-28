package com.cognora.ecom.live.service.impl;

import com.cognora.ecom.live.config.LiveProperties;
import com.cognora.ecom.live.domain.LiveStatuses;
import com.cognora.ecom.live.domain.entity.LiveRoom;
import com.cognora.ecom.live.domain.vo.WsTicketResponse;
import com.cognora.ecom.live.mapper.LiveRoomMapper;
import com.cognora.ecom.live.service.ILivePresenceService;
import com.cognora.ecom.live.service.ILiveTicketService;
import com.cognora.platform.common.exception.BusinessException;
import com.cognora.platform.common.tenant.TenantContextHolder;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.cfg.DateTimeFeature;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LiveTicketServiceImplTest {

    private static final UUID TENANT = UUID.fromString("019a0aee-0000-7000-8000-000000000002");

    @Mock
    private LiveRoomMapper roomMapper;
    @Mock
    private StringRedisTemplate redis;
    @Mock
    private ValueOperations<String, String> valueOps;
    @Mock
    private ILivePresenceService presenceService;

    private final ObjectMapper objectMapper = JsonMapper.builder()
            .disable(DateTimeFeature.WRITE_DATES_AS_TIMESTAMPS)
            .build();
    private LiveProperties properties;
    private ILiveTicketService service;

    @BeforeEach
    void setUp() {
        TenantContextHolder.setTenantId(TENANT);
        properties = new LiveProperties();
        service = new LiveTicketServiceImpl(roomMapper, redis, objectMapper, properties, presenceService);
        lenient().when(redis.opsForValue()).thenReturn(valueOps);
    }

    @AfterEach
    void tearDown() {
        TenantContextHolder.clear();
    }

    @Test
    void issuesTicketForLiveRoom() {
        when(roomMapper.selectById(1L))
                .thenReturn(new LiveRoom().setId(1L).setStatus(LiveStatuses.ROOM_LIVE).setPeakViewerCount(12));
        long before = System.currentTimeMillis();

        WsTicketResponse response = service.issue(1L, "u1");

        verify(presenceService).ensureActiveRoom(1L, 12);
        assertNotNull(response.ticket());
        assertEquals(43, response.ticket().length());
        assertEquals(60, response.expiresIn());
        assertEquals("/ecom-live-realtime/ws?roomId=1", response.wsPath());

        ArgumentCaptor<String> jsonCaptor = ArgumentCaptor.forClass(String.class);
        verify(valueOps).set(
                eq("live:ws:ticket:" + response.ticket()),
                jsonCaptor.capture(),
                eq(Duration.ofSeconds(60)));
        String json = jsonCaptor.getValue();
        assertTrue(json.contains("\"tenantId\":\"" + TENANT + "\""));
        assertTrue(json.contains("\"userId\":\"u1\""));
        assertTrue(json.contains("\"roomId\":1"));
        Matcher matcher = Pattern.compile("\"exp\":(\\d+)").matcher(json);
        assertTrue(matcher.find(), "exp field should be present: " + json);
        long exp;
        try {
            exp = Long.parseLong(matcher.group(1));
        } catch (NumberFormatException e) {
            fail("exp field should be a valid long but was: " + matcher.group(1) + ", json: " + json);
            return;
        }
        assertTrue(exp >= before + 55_000L && exp <= System.currentTimeMillis() + 65_000L);
    }

    @Test
    void rejectsNonLiveRoom() {
        when(roomMapper.selectById(1L))
                .thenReturn(new LiveRoom().setId(1L).setStatus(LiveStatuses.ROOM_PENDING));

        BusinessException ex = assertThrows(BusinessException.class, () -> service.issue(1L, "u1"));

        assertEquals(409, ex.getCode());
        assertEquals("ROOM_NOT_LIVE", ex.getMessage());
        verify(valueOps, never()).set(anyString(), anyString(), any(Duration.class));
    }

    @Test
    void rejectsUnknownRoom() {
        when(roomMapper.selectById(1L)).thenReturn(null);

        assertThrows(IllegalArgumentException.class, () -> service.issue(1L, "u1"));
        verify(valueOps, never()).set(anyString(), anyString(), any(Duration.class));
    }

    @Test
    void redisFailureReturns503TicketUnavailable() {
        when(roomMapper.selectById(1L))
                .thenReturn(new LiveRoom().setId(1L).setStatus(LiveStatuses.ROOM_LIVE));
        doThrow(new RedisConnectionFailureException("down"))
                .when(valueOps).set(anyString(), anyString(), any(Duration.class));

        BusinessException ex = assertThrows(BusinessException.class, () -> service.issue(1L, "u1"));

        assertEquals(503, ex.getCode());
        assertEquals("TICKET_UNAVAILABLE", ex.getMessage());
    }
}
