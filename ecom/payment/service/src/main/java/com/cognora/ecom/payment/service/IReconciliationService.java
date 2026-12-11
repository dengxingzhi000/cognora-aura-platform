package com.cognora.ecom.payment.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.IService;
import com.cognora.ecom.payment.domain.entity.Reconciliation;

import java.time.LocalDate;
import java.util.List;

public interface IReconciliationService extends IService<Reconciliation> {

    Page<Reconciliation> pageQuery(int page, int size, String channel, LocalDate from, LocalDate to);

    /**
     * 按日期 + 渠道幂等写入对账汇总：同一天同一渠道重复执行时覆盖旧值。
     */
    Reconciliation saveSummary(Reconciliation summary);

    List<Reconciliation> listByDate(LocalDate reconDate);

    void removeSummary(Long id);
}
