package com.cognora.platform.system.service.query;

import com.cognora.platform.common.domain.PageResult;
import com.cognora.platform.common.dto.user.LoginHistoryDTO;
import com.cognora.platform.common.exception.BusinessException;
import com.cognora.platform.common.tenant.TenantContextHolder;
import com.cognora.platform.system.mapper.UserLoginHistoryMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class UserLoginHistoryQueryServiceTest {

    private UserLoginHistoryMapper mapper;
    private UserLoginHistoryQueryService service;

    @BeforeEach
    void setUp() {
        mapper = mock(UserLoginHistoryMapper.class);
        service = new UserLoginHistoryQueryService(mapper);
        TenantContextHolder.setTenantId(UUID.randomUUID());
    }

    @AfterEach
    void tearDown() {
        TenantContextHolder.clear();
    }

    @Test
    void defaultsToLastThirtyDays() {
        UUID userId = UUID.randomUUID();
        when(mapper.count(any(), any(), any(), any(), any())).thenReturn(3L);
        when(mapper.selectPage(any(), any(), any(), any(), any(), anyLong(), anyInt()))
                .thenReturn(List.of(new LoginHistoryDTO()));

        PageResult<LoginHistoryDTO> result = service.query(userId, null, null, null, 1, 20);

        assertEquals(3L, result.getTotal().longValue());
        assertEquals(1, result.getRecords().size());
        verify(mapper).count(any(), any(), any(), any(), any());
    }

    @Test
    void rejectsRangeOverOneHundredEightyDays() {
        UUID userId = UUID.randomUUID();
        LocalDateTime start = LocalDateTime.now().minusDays(181);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.query(userId, start, LocalDateTime.now(), null, 1, 20));
        assertEquals(422, ex.getCode());
    }

    @Test
    void rejectsStartAfterEnd() {
        UUID userId = UUID.randomUUID();
        LocalDateTime start = LocalDateTime.now().plusDays(1);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.query(userId, start, LocalDateTime.now(), null, 1, 20));
        assertEquals(422, ex.getCode());
    }

    @Test
    void capsPageSizeAtHundred() {
        UUID userId = UUID.randomUUID();
        when(mapper.count(any(), any(), any(), any(), any())).thenReturn(0L);
        when(mapper.selectPage(any(), any(), any(), any(), any(), anyLong(), anyInt()))
                .thenReturn(List.of());

        PageResult<LoginHistoryDTO> result = service.query(userId, null, null, null, 1, 500);

        assertEquals(100L, result.getPageSize().longValue());
    }

    @Test
    void rejectsRangeOfMaxDaysPlusOneHour() {
        UUID userId = UUID.randomUUID();
        LocalDateTime end = LocalDateTime.now();

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.query(userId, end.minusDays(180).minusHours(1), end, null, 1, 20));

        assertEquals(422, ex.getCode());
    }

    @Test
    void allowsExactlyMaxDays() {
        UUID userId = UUID.randomUUID();
        LocalDateTime end = LocalDateTime.now();
        when(mapper.count(any(), any(), any(), any(), any())).thenReturn(0L);
        when(mapper.selectPage(any(), any(), any(), any(), any(), anyLong(), anyInt()))
                .thenReturn(List.of());

        PageResult<LoginHistoryDTO> result = service.query(userId, end.minusDays(180), end, null, 1, 20);

        assertEquals(0L, result.getTotal().longValue());
        assertEquals(0L, result.getPages().longValue());
    }

    @Test
    void nullUserIdReturnsEmptyPageWithoutDbQuery() {
        PageResult<LoginHistoryDTO> result = service.query(null, null, null, null, 0, 0);

        assertEquals(1L, result.getPageNum().longValue());
        assertEquals(20L, result.getPageSize().longValue());
        assertEquals(0L, result.getTotal().longValue());
        assertTrue(result.getRecords().isEmpty());
        verify(mapper, never()).count(any(), any(), any(), any(), any());
        verify(mapper, never()).selectPage(any(), any(), any(), any(), any(), anyLong(), anyInt());
    }

    @Test
    void nullMapperRecordsNormalizesToEmptyListAndPagesUseCeilDiv() {
        UUID userId = UUID.randomUUID();
        when(mapper.count(any(), any(), any(), any(), any())).thenReturn(101L);
        when(mapper.selectPage(any(), any(), any(), any(), any(), anyLong(), anyInt()))
                .thenReturn(null);

        PageResult<LoginHistoryDTO> result = service.query(userId, null, null, null, 1, 20);

        assertEquals(6L, result.getPages().longValue());
        assertTrue(result.getRecords().isEmpty());
    }

    @Test
    void blankOperationTypeIsNormalizedToNull() {
        UUID userId = UUID.randomUUID();
        when(mapper.count(any(), any(), any(), any(), isNull())).thenReturn(0L);
        when(mapper.selectPage(any(), any(), any(), any(), isNull(), anyLong(), anyInt()))
                .thenReturn(List.of());

        PageResult<LoginHistoryDTO> result = service.query(userId, null, null, "   ", 1, 20);

        assertEquals(0L, result.getTotal().longValue());
        verify(mapper).count(any(), eq(userId), any(), any(), isNull());
    }
}
