package com.cognora.ecom.live.service.impl;

import com.cognora.ecom.live.domain.LiveStatuses;
import com.cognora.ecom.live.domain.dto.InternalMessageRequest;
import com.cognora.ecom.live.domain.entity.LiveMessage;
import com.cognora.ecom.live.domain.entity.LiveRoom;
import com.cognora.ecom.live.domain.vo.LiveMessageView;
import com.cognora.ecom.live.mapper.LiveMessageMapper;
import com.cognora.ecom.live.mapper.LiveRoomMapper;
import com.cognora.ecom.live.realtime.LiveEventBroadcaster;
import com.cognora.ecom.live.realtime.LiveEventType;
import com.cognora.ecom.live.service.ILiveModerationService;
import com.cognora.ecom.live.service.ILiveRateLimiterService;
import com.cognora.ecom.live.service.ILiveRateLimiterService.ChatDecision;
import com.cognora.platform.common.exception.BusinessException;
import com.cognora.platform.common.tenant.TenantContextHolder;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.cfg.DateTimeFeature;
import tools.jackson.databind.json.JsonMapper;

import java.time.LocalDateTime;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LiveMessageServiceImplTest {

    private static final UUID TENANT = UUID.fromString("019a0aee-0000-7000-8000-000000000002");

    @Mock
    private LiveMessageMapper messageMapper;
    @Mock
    private LiveRoomMapper roomMapper;
    @Mock
    private ILiveRateLimiterService rateLimiter;
    @Mock
    private ILiveModerationService moderation;
    @Mock
    private LiveEventBroadcaster broadcaster;

    private final ObjectMapper objectMapper = JsonMapper.builder()
            .disable(DateTimeFeature.WRITE_DATES_AS_TIMESTAMPS)
            .build();

    private LiveMessageServiceImpl messageService;

    @BeforeEach
    void setUp() {
        TenantContextHolder.setTenantId(TENANT);
        messageService = new LiveMessageServiceImpl(roomMapper, rateLimiter, moderation, broadcaster);
        ReflectionTestUtils.setField(messageService, "baseMapper", messageMapper);
    }

    @AfterEach
    void tearDown() {
        TenantContextHolder.clear();
    }

    @Test
    void blockedContentIsNotSavedOrBroadcast() {
        when(moderation.sanitize("bad word")).thenReturn("bad word");
        doThrow(new BusinessException(400, HttpStatus.BAD_REQUEST, "MESSAGE_BLOCKED"))
                .when(moderation).validate("bad word");

        BusinessException ex = assertThrows(BusinessException.class,
                () -> messageService.post(1L, "bad word", LiveStatuses.MESSAGE_CHAT, null,
                        "user-1", "nick"));

        assertEquals(400, ex.getCode());
        assertEquals("MESSAGE_BLOCKED", ex.getMessage());
        verify(roomMapper, never()).selectById(any());
        verify(rateLimiter, never()).checkChat(any(), any());
        verify(messageMapper, never()).insert(any(LiveMessage.class));
        verify(broadcaster, never()).publishAfterCommit(any(), any(), any());
    }

    @Test
    void rateLimitedTooFastReturns429WithCode() {
        when(moderation.sanitize("hi")).thenReturn("hi");
        when(roomMapper.selectById(1L)).thenReturn(liveRoom(1L));
        when(rateLimiter.checkChat(1L, "user-1")).thenReturn(ChatDecision.TOO_FAST);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> messageService.post(1L, "hi", LiveStatuses.MESSAGE_CHAT, null,
                        "user-1", "nick"));

        assertEquals(429, ex.getCode());
        assertEquals(HttpStatus.TOO_MANY_REQUESTS, ex.getHttpStatus());
        assertEquals("CHAT_TOO_FAST", ex.getMessage());
        verify(messageMapper, never()).insert(any(LiveMessage.class));
        verify(broadcaster, never()).publishAfterCommit(any(), any(), any());
    }

    @Test
    void rateLimitedExceededReturns429WithCode() {
        when(moderation.sanitize("hi")).thenReturn("hi");
        when(roomMapper.selectById(1L)).thenReturn(liveRoom(1L));
        when(rateLimiter.checkChat(1L, "user-1")).thenReturn(ChatDecision.RATE_LIMITED);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> messageService.post(1L, "hi", LiveStatuses.MESSAGE_CHAT, null,
                        "user-1", "nick"));

        assertEquals(429, ex.getCode());
        assertEquals(HttpStatus.TOO_MANY_REQUESTS, ex.getHttpStatus());
        assertEquals("CHAT_RATE_LIMITED", ex.getMessage());
        verify(messageMapper, never()).insert(any(LiveMessage.class));
        verify(broadcaster, never()).publishAfterCommit(any(), any(), any());
    }

    @Test
    void postSanitizesSavesAndBroadcastsView() {
        when(moderation.sanitize("  he\u0007llo  ")).thenReturn("hello");
        when(roomMapper.selectById(1L)).thenReturn(liveRoom(1L));
        when(rateLimiter.checkChat(1L, "user-1")).thenReturn(ChatDecision.ALLOWED);
        when(messageMapper.insert(any(LiveMessage.class))).thenAnswer(invocation -> {
            LiveMessage saved = invocation.getArgument(0);
            saved.setId(123L);
            return 1;
        });

        LiveMessageView view = messageService.post(1L, "  he\u0007llo  ",
                LiveStatuses.MESSAGE_CHAT, 88L, "user-1", "nick");

        ArgumentCaptor<LiveMessage> inserted = ArgumentCaptor.forClass(LiveMessage.class);
        verify(messageMapper).insert(inserted.capture());
        LiveMessage saved = inserted.getValue();
        assertEquals(1L, saved.getRoomId());
        assertEquals("user-1", saved.getUserId());
        assertEquals("nick", saved.getNickname());
        assertEquals("hello", saved.getContent());
        assertEquals(LiveStatuses.MESSAGE_CHAT, saved.getType());
        assertEquals(88L, saved.getProductId());
        verify(moderation).validate("hello");

        assertEquals(123L, view.getId());
        assertEquals(1L, view.getRoomId());
        assertEquals("user-1", view.getUserId());
        assertEquals("nick", view.getNickname());
        assertEquals("hello", view.getContent());
        assertEquals(LiveStatuses.MESSAGE_CHAT, view.getType());
        assertEquals(88L, view.getProductId());
        assertNull(view.getClientMsgId());
        verify(broadcaster).publishAfterCommit(eq(LiveEventType.MESSAGE), eq(1L), same(view));
    }

    @Test
    void postRejectsRoomThatIsNotLive() {
        when(moderation.sanitize("hi")).thenReturn("hi");
        when(roomMapper.selectById(1L))
                .thenReturn(new LiveRoom().setId(1L).setStatus(LiveStatuses.ROOM_ENDED));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> messageService.post(1L, "hi", LiveStatuses.MESSAGE_CHAT, null,
                        "user-1", "nick"));

        assertEquals(409, ex.getCode());
        assertEquals(HttpStatus.CONFLICT, ex.getHttpStatus());
        assertEquals("ROOM_NOT_LIVE", ex.getMessage());
        verify(rateLimiter, never()).checkChat(anyLong(), anyString());
        verify(messageMapper, never()).insert(any(LiveMessage.class));
        verify(broadcaster, never()).publishAfterCommit(any(), any(), any());
    }

    @Test
    void postRejectsMissingRoom() {
        when(moderation.sanitize("hi")).thenReturn("hi");
        when(roomMapper.selectById(1L)).thenReturn(null);

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> messageService.post(1L, "hi", LiveStatuses.MESSAGE_CHAT, null,
                        "user-1", "nick"));

        assertEquals("Room not found: 1", ex.getMessage());
        verify(messageMapper, never()).insert(any(LiveMessage.class));
        verify(broadcaster, never()).publishAfterCommit(any(), any(), any());
    }

    @Test
    void postInternalRejectsNullRequest() {
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> messageService.postInternal(1L, null));

        assertEquals("request is required", ex.getMessage());
        verifyNoInteractions(moderation, roomMapper, rateLimiter, messageMapper, broadcaster);
    }

    @Test
    void postInternalRejectsBlankUserId() {
        InternalMessageRequest request = new InternalMessageRequest();
        request.setUserId("   ");
        request.setContent("hi");
        request.setClientMsgId("client-1");

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> messageService.postInternal(1L, request));

        assertEquals("userId is required", ex.getMessage());
        verifyNoInteractions(moderation, roomMapper, rateLimiter, messageMapper, broadcaster);
    }

    @Test
    void postInternalEchoesClientMsgIdInViewAndBroadcast() {
        when(moderation.sanitize("hello")).thenReturn("hello");
        when(roomMapper.selectById(2L)).thenReturn(liveRoom(2L));
        when(rateLimiter.checkChat(2L, "user-1")).thenReturn(ChatDecision.ALLOWED);
        when(messageMapper.insert(any(LiveMessage.class))).thenAnswer(invocation -> {
            LiveMessage saved = invocation.getArgument(0);
            saved.setId(456L);
            return 1;
        });
        InternalMessageRequest request = new InternalMessageRequest();
        request.setUserId("user-1");
        request.setContent("hello");
        request.setClientMsgId("client-1");

        LiveMessageView view = messageService.postInternal(2L, request);

        assertEquals(456L, view.getId());
        assertEquals(2L, view.getRoomId());
        assertEquals("client-1", view.getClientMsgId());
        assertEquals("观众", view.getNickname());
        assertEquals(LiveStatuses.MESSAGE_CHAT, view.getType());

        ArgumentCaptor<LiveMessage> inserted = ArgumentCaptor.forClass(LiveMessage.class);
        verify(messageMapper).insert(inserted.capture());
        assertEquals("观众", inserted.getValue().getNickname());
        assertEquals(LiveStatuses.MESSAGE_CHAT, inserted.getValue().getType());

        ArgumentCaptor<Object> payload = ArgumentCaptor.forClass(Object.class);
        verify(broadcaster).publishAfterCommit(eq(LiveEventType.MESSAGE), eq(2L), payload.capture());
        assertSame(view, payload.getValue());
        LiveMessageView broadcast = (LiveMessageView) payload.getValue();
        assertEquals("client-1", broadcast.getClientMsgId());
        assertEquals(456L, broadcast.getId());
    }

    @Test
    void postInternalKeepsProvidedNicknameAndAllowsMissingClientMsgId() {
        when(moderation.sanitize("hello")).thenReturn("hello");
        when(roomMapper.selectById(2L)).thenReturn(liveRoom(2L));
        when(rateLimiter.checkChat(2L, "user-1")).thenReturn(ChatDecision.ALLOWED);
        when(messageMapper.insert(any(LiveMessage.class))).thenReturn(1);
        InternalMessageRequest request = new InternalMessageRequest();
        request.setUserId("user-1");
        request.setNickname("系统通知");
        request.setContent("hello");

        LiveMessageView view = messageService.postInternal(2L, request);

        assertEquals("系统通知", view.getNickname());
        assertNull(view.getClientMsgId());
        verify(broadcaster).publishAfterCommit(eq(LiveEventType.MESSAGE), eq(2L), same(view));
    }

    @Test
    void viewSerializesSnowflakeIdsAsStringsAndOmitsTenantAndNullClientMsgId() throws Exception {
        LiveMessageView view = new LiveMessageView()
                .setId(123L)
                .setRoomId(9L)
                .setUserId("user-1")
                .setNickname("nick")
                .setContent("hello")
                .setType(LiveStatuses.MESSAGE_CHAT)
                .setProductId(77L)
                .setCreatedAt(LocalDateTime.of(2026, 12, 24, 12, 0));

        String json = objectMapper.writeValueAsString(view);

        assertTrue(json.contains("\"id\":\"123\""), json);
        assertTrue(json.contains("\"roomId\":\"9\""), json);
        assertTrue(json.contains("\"productId\":\"77\""), json);
        assertTrue(json.contains("\"createdAt\":\"2026-12-24T12:00"), json);
        assertFalse(json.contains("tenantId"), json);
        assertFalse(json.contains("clientMsgId"), json);
    }

    @Test
    void viewSerializesClientMsgIdWhenPresent() throws Exception {
        LiveMessageView view = LiveMessageView.from(new LiveMessage()
                .setId(123L)
                .setRoomId(9L)
                .setType(LiveStatuses.MESSAGE_CHAT));
        view.setClientMsgId("client-1");

        String json = objectMapper.writeValueAsString(view);

        assertTrue(json.contains("\"clientMsgId\":\"client-1\""), json);
    }

    private static LiveRoom liveRoom(Long id) {
        return new LiveRoom().setId(id).setStatus(LiveStatuses.ROOM_LIVE);
    }
}
