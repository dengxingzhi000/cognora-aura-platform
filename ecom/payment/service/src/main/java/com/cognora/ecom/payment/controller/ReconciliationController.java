package com.cognora.ecom.payment.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.cognora.ecom.payment.domain.entity.Reconciliation;
import com.cognora.ecom.payment.service.IReconciliationService;
import com.cognora.platform.common.log.annotation.AuditLog;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RequiredArgsConstructor
@Slf4j
@RestController
@RequestMapping("/api/v1/payment-reconciliations")
@Tag(name = "支付对账", description = "按日期与渠道的对账汇总录入与查询接口。")
public class ReconciliationController {

    private final IReconciliationService reconciliationService;

    @Operation(summary = "分页查询对账", description = "按渠道与日期区间分页查询对账汇总。")
    @GetMapping("/page")
    @PreAuthorize("hasAuthority('payment:reconciliation:page')")
    public Page<Reconciliation> page(@RequestParam(defaultValue = "1") int page,
                                     @RequestParam(defaultValue = "20") int size,
                                     @Parameter(description = "渠道名") @RequestParam(required = false) String channel,
                                     @Parameter(description = "起始日期 yyyy-MM-dd")
                                     @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                     @Parameter(description = "结束日期 yyyy-MM-dd")
                                     @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return reconciliationService.pageQuery(page, size, channel, from, to);
    }

    @Operation(summary = "按日期查询对账", description = "列出指定对账日期下所有渠道的汇总。")
    @GetMapping("/date/{reconDate}")
    @PreAuthorize("hasAuthority('payment:reconciliation:list-by-date')")
    public List<Reconciliation> listByDate(
            @Parameter(description = "对账日期 yyyy-MM-dd")
            @PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate reconDate) {
        return reconciliationService.listByDate(reconDate);
    }

    @Operation(summary = "录入对账汇总", description = "按日期 + 渠道幂等写入对账汇总，重复执行覆盖旧值。")
    @PostMapping
    @PreAuthorize("hasAuthority('payment:reconciliation:create')")
    @AuditLog(operation = "录入支付对账汇总", businessType = "PAYMENT", riskLevel = 3)
    public Reconciliation save(@RequestBody Reconciliation summary) {
        log.info("[API] Save reconciliation: date={}, channel={}", summary.getReconDate(), summary.getChannel());
        return reconciliationService.saveSummary(summary);
    }

    @Operation(summary = "删除对账汇总", description = "删除指定对账记录；重新对账请用录入接口幂等覆盖。")
    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('payment:reconciliation:delete')")
    @AuditLog(operation = "删除支付对账汇总", businessType = "PAYMENT", riskLevel = 4)
    public boolean delete(@Parameter(description = "对账记录 ID") @PathVariable Long id) {
        reconciliationService.removeSummary(id);
        return true;
    }
}
