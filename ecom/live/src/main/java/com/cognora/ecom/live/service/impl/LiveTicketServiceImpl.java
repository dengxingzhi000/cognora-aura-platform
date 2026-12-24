package com.cognora.ecom.live.service.impl;

import com.cognora.ecom.live.config.LiveProperties;
import com.cognora.ecom.live.domain.LiveStatuses;
import com.cognora.ecom.live.domain.entity.LiveRoom;
import com.cognora.ecom.live.domain.vo.WsTicketResponse;
import com.cognora.ecom.live.mapper.LiveRoomMapper;
import com.cognora.ecom.live.realtime.LiveRedisKeys;
import com.cognora.ecom.live.realtime.WsTicketPayload;
import com.cognora.ecom.live.service.ILivePresenceService;
import com.cognora.ecom.live.service.ILiveTicketService;
import com.cognora.platform.common.exception.BusinessException;
import com.cognora.platform.common.tenant.TenantContextHolder;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import tools.jackson.databind.ObjectMapper;

import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;

/**
 * 一次性 WebSocket 票据签发：32 字节随机数 base64url，写 Redis 带 TTL，仅 LIVE 房间可签发。
 */
@RequiredArgsConstructor
@Slf4j
@Service
public class LiveTicketServiceImpl implements ILiveTicketService {

    private static final int TICKET_BYTES = 32;
    private static final String WS_PATH_PREFIX = "/ecom-live-realtime/ws?roomId=";

    private final LiveRoomMapper roomMapper;
    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    private final LiveProperties properties;
    private final ILivePresenceService presenceService;
    private final SecureRandom secureRandom = new SecureRandom();

    @Override
    public WsTicketResponse issue(Long roomId, String userId) {
        if (roomId == null) {
            throw new IllegalArgumentException("roomId is required");
        }
        if (!StringUtils.hasText(userId)) {
            throw new IllegalArgumentException("userId is required");
        }
        LiveRoom room = roomMapper.selectById(roomId);
        if (room == null) {
            throw new IllegalArgumentException("Room not found: " + roomId);
        }
        if (!LiveStatuses.ROOM_LIVE.equals(room.getStatus())) {
            throw new BusinessException(409, HttpStatus.CONFLICT, "ROOM_NOT_LIVE");
        }
        // 现有 LIVE 房间（部署前遗留/种子房间）可能不在 active:rooms；取票时登记，
        // 保证后续在线数与点赞回写任务能扫描到该房间。
        presenceService.ensureActiveRoom(roomId, room.getPeakViewerCount() == null ? 0 : room.getPeakViewerCount());
        int ttlSeconds = properties.getTicket().getTtlSeconds();
        String tenantId = TenantContextHolder.getRequiredTenantId().toString();
        long exp = System.currentTimeMillis() + ttlSeconds * 1000L;
        String ticket = nextTicket();
        WsTicketPayload payload = new WsTicketPayload(tenantId, userId, roomId, exp);
        try {
            String json = objectMapper.writeValueAsString(payload);
            redisTemplate.opsForValue().set(
                    LiveRedisKeys.wsTicket(ticket),
                    json,
                    Duration.ofSeconds(ttlSeconds));
        } catch (DataAccessException ex) {
            log.warn("Failed to store ws ticket in redis: roomId={}", roomId, ex);
            throw new BusinessException(503, HttpStatus.SERVICE_UNAVAILABLE, "TICKET_UNAVAILABLE");
        }
        return new WsTicketResponse(ticket, ttlSeconds, WS_PATH_PREFIX + roomId);
    }

    private String nextTicket() {
        byte[] bytes = new byte[TICKET_BYTES];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
