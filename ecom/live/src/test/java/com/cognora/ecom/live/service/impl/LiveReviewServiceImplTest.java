package com.cognora.ecom.live.service.impl;

import com.cognora.ecom.live.domain.LiveStatuses;
import com.cognora.ecom.live.domain.entity.LiveReview;
import com.cognora.ecom.live.domain.entity.LiveRoom;
import com.cognora.ecom.live.mapper.LiveReviewMapper;
import com.cognora.ecom.live.mapper.LiveRoomMapper;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LiveReviewServiceImplTest {

    @Mock
    private LiveReviewMapper reviewMapper;
    @Mock
    private LiveRoomMapper roomMapper;

    private LiveReviewServiceImpl reviewService;

    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(
                new MapperBuilderAssistant(new MybatisConfiguration(), ""), LiveRoom.class);
    }

    @BeforeEach
    void setUp() {
        reviewService = new LiveReviewServiceImpl(roomMapper);
        ReflectionTestUtils.setField(reviewService, "baseMapper", reviewMapper);
    }

    @Test
    void createReviewDefaultsToPendingAndBindsCurrentUser() {
        when(roomMapper.selectById(1L))
                .thenReturn(new LiveRoom().setId(1L).setStatus(LiveStatuses.ROOM_LIVE));
        when(reviewMapper.insert(any(LiveReview.class))).thenReturn(1);

        LiveReview review = new LiveReview().setRating(5).setContent("讲得很清楚");

        LiveReview saved = reviewService.createReview(1L, review, "user-1");

        assertEquals("user-1", saved.getUserId());
        assertEquals(LiveStatuses.REVIEW_PENDING, saved.getStatus());
        assertEquals(Boolean.FALSE, saved.getAnonymous());
    }

    @Test
    void createReviewRejectsInvalidRating() {
        when(roomMapper.selectById(1L))
                .thenReturn(new LiveRoom().setId(1L).setStatus(LiveStatuses.ROOM_LIVE));

        assertThrows(IllegalArgumentException.class,
                () -> reviewService.createReview(1L, new LiveReview().setRating(6), "user-1"));
    }

    @Test
    void moderateApprovedReviewRecomputesRoomRating() {
        LiveReview review = new LiveReview().setId(9L).setRoomId(1L)
                .setRating(5).setStatus(LiveStatuses.REVIEW_PENDING);
        when(reviewMapper.selectById(9L)).thenReturn(review);
        when(reviewMapper.updateById(any(LiveReview.class))).thenReturn(1);
        when(reviewMapper.selectList(any())).thenReturn(List.of(review.setStatus(LiveStatuses.REVIEW_APPROVED)));
        when(roomMapper.update(any(), any())).thenReturn(1);

        LiveReview moderated = reviewService.moderate(9L, LiveStatuses.REVIEW_APPROVED, null);

        assertEquals(LiveStatuses.REVIEW_APPROVED, moderated.getStatus());
        verify(roomMapper).update(any(), any());
    }

    @Test
    void deleteOwnReviewRejectsAnotherUser() {
        LiveReview review = new LiveReview().setId(9L).setRoomId(1L).setUserId("user-2");
        when(reviewMapper.selectById(9L)).thenReturn(review);

        assertThrows(AccessDeniedException.class,
                () -> reviewService.deleteOwnReview(1L, 9L, "user-1"));
    }
}
