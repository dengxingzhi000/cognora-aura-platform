package com.cognora.ecom.live.service.impl;

import com.cognora.ecom.live.domain.LiveStatuses;
import com.cognora.ecom.live.domain.entity.LiveRoom;
import com.cognora.ecom.live.domain.vo.PresenceSnapshot;
import com.cognora.ecom.live.mapper.LiveProductMapper;
import com.cognora.ecom.live.mapper.LiveRoomMapper;
import com.cognora.ecom.live.realtime.LiveEventBroadcaster;
import com.cognora.ecom.live.realtime.LiveEventType;
import com.cognora.ecom.live.realtime.event.RoomStatusPayload;
import com.cognora.ecom.live.service.ILiveLikeService;
import com.cognora.ecom.live.service.ILivePresenceService;
import com.cognora.platform.common.exception.BusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LiveRoomServiceImplTest {

    @Mock
    private LiveRoomMapper roomMapper;
    @Mock
    private LiveProductMapper productMapper;
    @Mock
    private ILiveLikeService likeService;
    @Mock
    private ILivePresenceService presenceService;
    @Mock
    private LiveEventBroadcaster broadcaster;

    private LiveRoomServiceImpl roomService;

    @BeforeEach
    void setUp() {
        roomService = new LiveRoomServiceImpl(productMapper, likeService, presenceService, broadcaster);
        ReflectionTestUtils.setField(roomService, "baseMapper", roomMapper);
    }

    @Test
    void createRoomRequiresTitle() {
        LiveRoom room = new LiveRoom().setAnchorId("anchor-1");

        assertThrows(IllegalArgumentException.class, () -> roomService.createRoom(room));
    }

    @Test
    void createRoomGeneratesRoomNoAndInitialisesCounters() {
        when(roomMapper.insert(any(LiveRoom.class))).thenReturn(1);

        LiveRoom saved = roomService.createRoom(new LiveRoom()
                .setTitle("开播测试")
                .setAnchorId("anchor-1"));

        assertEquals(LiveStatuses.ROOM_PENDING, saved.getStatus());
        assertNotNull(saved.getRoomNo());
        assertTrue(saved.getRoomNo().startsWith("LR"));
        assertEquals(0, saved.getViewerCount());
        assertEquals(0L, saved.getLikeCount());
        assertEquals(0, saved.getTipCount());
    }

    @Test
    void startRoomMovesPendingRoomToLiveAndInitialisesPresenceAndLike() {
        LiveRoom room = new LiveRoom().setId(1L).setStatus(LiveStatuses.ROOM_PENDING)
                .setPeakViewerCount(5).setLikeCount(9L);
        when(roomMapper.selectById(1L)).thenReturn(room);
        when(roomMapper.updateById(any(LiveRoom.class))).thenReturn(1);

        LiveRoom started = roomService.startRoom(1L);

        assertEquals(LiveStatuses.ROOM_LIVE, started.getStatus());
        assertNotNull(started.getStartedAt());
        assertEquals(0, started.getViewerCount());
        verify(presenceService).activateRoom(1L, 5);
        verify(likeService).initRoom(1L, 9L);
        verify(broadcaster).publishAfterCommit(eq(LiveEventType.ROOM_STATUS), eq(1L),
                any(RoomStatusPayload.class));
    }

    @Test
    void endRoomWritesPresenceAndPublishesEndedEvent() {
        LiveRoom room = new LiveRoom().setId(1L).setStatus(LiveStatuses.ROOM_LIVE)
                .setPeakViewerCount(5).setLikeCount(10L)
                .setStartedAt(LocalDateTime.of(2026, 1, 1, 0, 0));
        when(roomMapper.selectById(1L)).thenReturn(room);
        when(roomMapper.updateById(any(LiveRoom.class))).thenReturn(1);
        when(presenceService.snapshot(1L)).thenReturn(new PresenceSnapshot(7, 8, false));
        when(likeService.forceFlush(1L)).thenReturn(20L);

        LiveRoom ended = roomService.endRoom(1L);

        assertEquals(LiveStatuses.ROOM_ENDED, ended.getStatus());
        assertEquals(0, ended.getViewerCount());
        assertEquals(8, ended.getPeakViewerCount());
        assertEquals(20L, ended.getLikeCount());
        assertNotNull(ended.getEndedAt());
        verify(presenceService).deactivateRoom(1L);
        verify(likeService).reset(1L);
        ArgumentCaptor<RoomStatusPayload> payload = ArgumentCaptor.forClass(RoomStatusPayload.class);
        verify(broadcaster).publishAfterCommit(eq(LiveEventType.ROOM_STATUS), eq(1L), payload.capture());
        assertEquals(LiveStatuses.ROOM_ENDED, payload.getValue().status());
    }

    @Test
    void endRoomRejectsRoomThatIsNotLive() {
        when(roomMapper.selectById(1L))
                .thenReturn(new LiveRoom().setId(1L).setStatus(LiveStatuses.ROOM_PENDING));

        assertThrows(IllegalStateException.class, () -> roomService.endRoom(1L));
        verifyNoInteractions(presenceService, likeService, broadcaster);
    }

    @Test
    void viewReturnsZeroForNonLiveRoomWithoutRedisOrDatabaseWrite() {
        when(roomMapper.selectById(1L))
                .thenReturn(new LiveRoom().setId(1L).setStatus(LiveStatuses.ROOM_PENDING));

        assertEquals(0, roomService.view(1L));

        verifyNoInteractions(presenceService, likeService, broadcaster);
        verify(roomMapper, never()).update(any(), any());
    }

    @Test
    void viewReturnsPresenceOnlineForLiveRoomWithoutDatabaseWrite() {
        when(roomMapper.selectById(1L))
                .thenReturn(new LiveRoom().setId(1L).setStatus(LiveStatuses.ROOM_LIVE).setPeakViewerCount(5));
        when(presenceService.online(1L)).thenReturn(42);

        assertEquals(42, roomService.view(1L));

        verify(presenceService).ensureActiveRoom(1L, 5);
        verify(roomMapper, never()).update(any(), any());
    }

    @Test
    void likeDelegatesToRedisBackedServiceAndInitialisesMissingBaseline() {
        when(roomMapper.selectById(1L))
                .thenReturn(new LiveRoom().setId(1L).setStatus(LiveStatuses.ROOM_LIVE)
                        .setPeakViewerCount(5).setLikeCount(8600L));
        when(likeService.like(1L, "u1")).thenReturn(8601L);

        assertEquals(8601L, roomService.like(1L, "u1"));

        verify(presenceService).ensureActiveRoom(1L, 5);
        verify(likeService).initRoomIfAbsent(1L, 8600L);
        verify(likeService).like(1L, "u1");
    }

    @Test
    void likeRejectsNonLiveRoom() {
        when(roomMapper.selectById(1L))
                .thenReturn(new LiveRoom().setId(1L).setStatus(LiveStatuses.ROOM_PENDING));

        BusinessException ex = assertThrows(BusinessException.class, () -> roomService.like(1L, "u1"));
        assertEquals(409, ex.getCode());
        assertEquals("ROOM_NOT_LIVE", ex.getMessage());
        verifyNoInteractions(likeService);
    }

    @Test
    void likeFallsBackToDatabaseIncrementWhenRedisUnavailable() {
        LiveRoom liveRoom = new LiveRoom().setId(1L).setStatus(LiveStatuses.ROOM_LIVE);
        LiveRoom afterUpdate = new LiveRoom().setId(1L).setStatus(LiveStatuses.ROOM_LIVE).setLikeCount(6L);
        when(roomMapper.selectById(1L)).thenReturn(liveRoom, afterUpdate);
        when(likeService.like(1L, "u1")).thenThrow(new RedisConnectionFailureException("down"));
        when(roomMapper.update(isNull(), any())).thenReturn(1);

        assertEquals(6L, roomService.like(1L, "u1"));

        verify(roomMapper).update(isNull(), any());
        verify(roomMapper, times(2)).selectById(1L);
    }

    @Test
    void pageQueryRejectsInvalidPagination() {
        assertThrows(IllegalArgumentException.class,
                () -> roomService.pageQuery(0, 20, null, null, null));
        assertThrows(IllegalArgumentException.class,
                () -> roomService.pageQuery(1, 101, null, null, null));
    }
}
