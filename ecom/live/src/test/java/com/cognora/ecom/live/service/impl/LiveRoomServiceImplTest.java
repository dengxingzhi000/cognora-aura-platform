package com.cognora.ecom.live.service.impl;

import com.cognora.ecom.live.domain.LiveStatuses;
import com.cognora.ecom.live.domain.entity.LiveRoom;
import com.cognora.ecom.live.mapper.LiveProductMapper;
import com.cognora.ecom.live.mapper.LiveRoomMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LiveRoomServiceImplTest {

    @Mock
    private LiveRoomMapper roomMapper;

    @Mock
    private LiveProductMapper productMapper;

    private LiveRoomServiceImpl roomService;

    @BeforeEach
    void setUp() {
        roomService = new LiveRoomServiceImpl(productMapper);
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
    void startRoomMovesPendingRoomToLive() {
        LiveRoom room = new LiveRoom().setId(1L).setStatus(LiveStatuses.ROOM_PENDING);
        when(roomMapper.selectById(1L)).thenReturn(room);
        when(roomMapper.updateById(any(LiveRoom.class))).thenReturn(1);

        LiveRoom started = roomService.startRoom(1L);

        assertEquals(LiveStatuses.ROOM_LIVE, started.getStatus());
        assertNotNull(started.getStartedAt());
    }

    @Test
    void endRoomRejectsRoomThatIsNotLive() {
        when(roomMapper.selectById(1L))
                .thenReturn(new LiveRoom().setId(1L).setStatus(LiveStatuses.ROOM_PENDING));

        assertThrows(IllegalStateException.class, () -> roomService.endRoom(1L));
    }

    @Test
    void pageQueryRejectsInvalidPagination() {
        assertThrows(IllegalArgumentException.class,
                () -> roomService.pageQuery(0, 20, null, null, null));
        assertThrows(IllegalArgumentException.class,
                () -> roomService.pageQuery(1, 101, null, null, null));
    }
}
