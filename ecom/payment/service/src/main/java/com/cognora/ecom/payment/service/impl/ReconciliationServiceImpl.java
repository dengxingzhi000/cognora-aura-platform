package com.cognora.ecom.payment.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.cognora.ecom.payment.domain.entity.Reconciliation;
import com.cognora.ecom.payment.mapper.ReconciliationMapper;
import com.cognora.ecom.payment.service.IReconciliationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@RequiredArgsConstructor
@Slf4j
@Service
public class ReconciliationServiceImpl extends ServiceImpl<ReconciliationMapper, Reconciliation>
        implements IReconciliationService {

    @Override
    public Page<Reconciliation> pageQuery(int page, int size, String channel, LocalDate from, LocalDate to) {
        LambdaQueryWrapper<Reconciliation> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(StringUtils.hasText(channel), Reconciliation::getChannel, channel)
                .ge(from != null, Reconciliation::getReconDate, from)
                .le(to != null, Reconciliation::getReconDate, to)
                .orderByDesc(Reconciliation::getReconDate);
        return page(new Page<>(page, size), wrapper);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Reconciliation saveSummary(Reconciliation summary) {
        if (summary.getReconDate() == null || !StringUtils.hasText(summary.getChannel())) {
            throw new IllegalArgumentException("reconDate and channel are required");
        }
        Reconciliation existing = getOne(new LambdaQueryWrapper<Reconciliation>()
                .eq(Reconciliation::getReconDate, summary.getReconDate())
                .eq(Reconciliation::getChannel, summary.getChannel())
                .last("LIMIT 1"));
        if (existing == null) {
            if (summary.getCreatedAt() == null) {
                summary.setCreatedAt(LocalDateTime.now());
            }
            if (summary.getStatus() == null) {
                summary.setStatus(1);
            }
            save(summary);
            log.info("Reconciliation created: date={}, channel={}", summary.getReconDate(), summary.getChannel());
            return summary;
        }
        existing.setTotalCount(summary.getTotalCount());
        existing.setTotalAmount(summary.getTotalAmount());
        existing.setSuccessCount(summary.getSuccessCount());
        existing.setSuccessAmount(summary.getSuccessAmount());
        existing.setDiffCount(summary.getDiffCount());
        existing.setDiffAmount(summary.getDiffAmount());
        if (summary.getStatus() != null) {
            existing.setStatus(summary.getStatus());
        }
        updateById(existing);
        return existing;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void removeSummary(Long id) {
        removeById(id);
        log.info("Reconciliation removed: id={}", id);
    }

    @Override
    public List<Reconciliation> listByDate(LocalDate reconDate) {
        return list(new LambdaQueryWrapper<Reconciliation>()
                .eq(Reconciliation::getReconDate, reconDate)
                .orderByAsc(Reconciliation::getChannel));
    }
}
