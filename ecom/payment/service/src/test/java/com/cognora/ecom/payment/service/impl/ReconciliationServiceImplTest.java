package com.cognora.ecom.payment.service.impl;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.cognora.ecom.payment.domain.entity.Reconciliation;
import com.cognora.ecom.payment.mapper.ReconciliationMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReconciliationServiceImplTest {

    @Mock private ReconciliationMapper reconciliationMapper;

    private ReconciliationServiceImpl reconciliationService;

    @BeforeEach
    void setUp() {
        reconciliationService = new ReconciliationServiceImpl();
        ReflectionTestUtils.setField(reconciliationService, "baseMapper", reconciliationMapper);
    }

    @Test
    void rejectsSummaryWithoutReconDate() {
        assertThrows(IllegalArgumentException.class,
                () -> reconciliationService.saveSummary(new Reconciliation().setChannel("alipay")));

        verify(reconciliationMapper, never()).insert(any(Reconciliation.class));
    }

    @Test
    void rejectsSummaryWithBlankChannel() {
        assertThrows(IllegalArgumentException.class,
                () -> reconciliationService.saveSummary(
                        new Reconciliation().setReconDate(LocalDate.of(2026, 1, 1)).setChannel(" ")));

        verify(reconciliationMapper, never()).insert(any(Reconciliation.class));
    }

    @Test
    void insertsASummaryThatDoesNotExistYet() {
        when(reconciliationMapper.selectOne(any(Wrapper.class), eq(true))).thenReturn(null);
        when(reconciliationMapper.insert(any(Reconciliation.class))).thenReturn(1);

        Reconciliation saved = reconciliationService.saveSummary(new Reconciliation()
                .setReconDate(LocalDate.of(2026, 1, 1))
                .setChannel("alipay")
                .setTotalCount(10)
                .setTotalAmount(new BigDecimal("100.00")));

        assertNotNull(saved.getCreatedAt());
        assertEquals(1, saved.getStatus());
        verify(reconciliationMapper).insert(any(Reconciliation.class));
    }

    @Test
    void keepsSuppliedCreatedAtAndStatusOnInsert() {
        LocalDateTime createdAt = LocalDateTime.of(2026, 1, 1, 8, 0);
        when(reconciliationMapper.selectOne(any(Wrapper.class), eq(true))).thenReturn(null);
        when(reconciliationMapper.insert(any(Reconciliation.class))).thenReturn(1);

        Reconciliation saved = reconciliationService.saveSummary(new Reconciliation()
                .setReconDate(LocalDate.of(2026, 1, 1))
                .setChannel("alipay")
                .setCreatedAt(createdAt)
                .setStatus(0));

        assertEquals(createdAt, saved.getCreatedAt());
        assertEquals(0, saved.getStatus());
    }

    @Test
    void overwritesTheCountersOfAnExistingSummary() {
        Reconciliation existing = new Reconciliation()
                .setId(7L)
                .setReconDate(LocalDate.of(2026, 1, 1))
                .setChannel("alipay")
                .setStatus(1);
        when(reconciliationMapper.selectOne(any(Wrapper.class), eq(true))).thenReturn(existing);
        when(reconciliationMapper.updateById(any(Reconciliation.class))).thenReturn(1);

        Reconciliation updated = reconciliationService.saveSummary(new Reconciliation()
                .setReconDate(LocalDate.of(2026, 1, 1))
                .setChannel("alipay")
                .setTotalCount(20)
                .setTotalAmount(new BigDecimal("200.00"))
                .setSuccessCount(18)
                .setSuccessAmount(new BigDecimal("180.00"))
                .setDiffCount(2)
                .setDiffAmount(new BigDecimal("20.00"))
                .setStatus(2));

        assertSame(existing, updated);
        assertEquals(20, updated.getTotalCount());
        assertEquals(new BigDecimal("200.00"), updated.getTotalAmount());
        assertEquals(18, updated.getSuccessCount());
        assertEquals(new BigDecimal("180.00"), updated.getSuccessAmount());
        assertEquals(2, updated.getDiffCount());
        assertEquals(new BigDecimal("20.00"), updated.getDiffAmount());
        assertEquals(2, updated.getStatus());
        verify(reconciliationMapper).updateById(existing);
        verify(reconciliationMapper, never()).insert(any(Reconciliation.class));
    }

    @Test
    void keepsTheStatusOfAnExistingSummaryWhenThePatchOmitsIt() {
        Reconciliation existing = new Reconciliation()
                .setId(7L)
                .setReconDate(LocalDate.of(2026, 1, 1))
                .setChannel("alipay")
                .setStatus(3);
        when(reconciliationMapper.selectOne(any(Wrapper.class), eq(true))).thenReturn(existing);
        when(reconciliationMapper.updateById(any(Reconciliation.class))).thenReturn(1);

        Reconciliation updated = reconciliationService.saveSummary(new Reconciliation()
                .setReconDate(LocalDate.of(2026, 1, 1))
                .setChannel("alipay")
                .setTotalCount(5));

        assertEquals(3, updated.getStatus());
    }

    @Test
    void removesSummaryById() {
        when(reconciliationMapper.deleteById(3L)).thenReturn(1);

        reconciliationService.removeSummary(3L);

        verify(reconciliationMapper).deleteById(3L);
    }

    @Test
    void pagesWithChannelAndPeriodFilters() {
        Page<Reconciliation> mapperPage = new Page<>(1, 10);
        when(reconciliationMapper.selectPage(any(Page.class), any())).thenReturn(mapperPage);

        Page<Reconciliation> result = reconciliationService.pageQuery(1, 10, "alipay",
                LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 31));

        assertSame(mapperPage, result);
        verify(reconciliationMapper).selectPage(any(Page.class), any());
    }

    @Test
    void pagesWithoutFilters() {
        Page<Reconciliation> mapperPage = new Page<>(3, 50);
        when(reconciliationMapper.selectPage(any(Page.class), any())).thenReturn(mapperPage);

        Page<Reconciliation> result = reconciliationService.pageQuery(3, 50, null, null, null);

        assertSame(mapperPage, result);
    }

    @Test
    void listsTheSummariesOfOneDay() {
        Reconciliation first = new Reconciliation().setId(1L).setChannel("alipay");
        Reconciliation second = new Reconciliation().setId(2L).setChannel("wechat");
        when(reconciliationMapper.selectList(any(Wrapper.class))).thenReturn(List.of(first, second));

        List<Reconciliation> result = reconciliationService.listByDate(LocalDate.of(2026, 1, 1));

        assertEquals(2, result.size());
        assertSame(first, result.get(0));
        verify(reconciliationMapper).selectList(any(Wrapper.class));
    }
}
