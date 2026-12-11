package com.cognora.ecom.promotion.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.cognora.ecom.promotion.domain.entity.AbTest;
import com.cognora.ecom.promotion.domain.entity.AbTestAssignment;
import com.cognora.ecom.promotion.service.IAbTestService;
import com.cognora.platform.common.log.annotation.AuditLog;
import com.cognora.platform.common.web.ownership.OwnershipGuard;
import com.cognora.platform.common.web.util.SecurityUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;

@RequiredArgsConstructor
@Slf4j
@RestController
@RequestMapping("/api/v1/promotions/ab-tests")
@Tag(name = "A/B 实验", description = "实验维护、状态切换与分流命中的接口。")
public class AbTestController {

    private final IAbTestService abTestService;

    @Operation(summary = "分页查询实验", description = "按状态与实验名称关键字分页查询 A/B 实验。")
    @GetMapping("/page")
    public Page<AbTest> page(@RequestParam(defaultValue = "1") int page,
                             @RequestParam(defaultValue = "20") int size,
                             @Parameter(description = "状态：1-进行中，0-已停止") @RequestParam(required = false) Integer status,
                             @Parameter(description = "实验名称关键字") @RequestParam(required = false) String keyword) {
        return abTestService.pageQuery(page, size, status, keyword);
    }

    @Operation(summary = "新建实验", description = "新建 A/B 实验，变体与流量分配以 JSON 保存。")
    @PostMapping
    @AuditLog(operation = "新建A/B实验", businessType = "PROMOTION", riskLevel = 3)
    public AbTest create(@RequestBody AbTest test) {
        log.info("[API] Create A/B test: name={}", test.getTestName());
        return abTestService.createTest(test);
    }

    @Operation(summary = "更新实验", description = "更新实验名称、类型、变体、流量分配与时间窗；未提供的字段保持原值。")
    @PutMapping("/{id}")
    @AuditLog(operation = "更新A/B实验", businessType = "PROMOTION", riskLevel = 3)
    public AbTest update(@Parameter(description = "实验 ID") @PathVariable Long id,
                         @RequestBody AbTest patch) {
        return abTestService.updateTest(id, patch);
    }

    @Operation(summary = "切换实验状态", description = "启动或停止指定实验。")
    @PutMapping("/{id}/status")
    @AuditLog(operation = "切换A/B实验状态", businessType = "PROMOTION", riskLevel = 3)
    public AbTest updateStatus(@Parameter(description = "实验 ID") @PathVariable Long id,
                               @Parameter(description = "目标状态") @RequestParam Integer status) {
        return abTestService.updateStatus(id, status);
    }

    @Operation(summary = "命中实验变体", description = "为当前登录用户在指定实验中幂等分配变体。")
    @PostMapping("/{id}/assign")
    public AbTestAssignment assign(@Parameter(description = "实验 ID") @PathVariable Long id) {
        String currentUserId = SecurityUtils.requireCurrentUserUuid().toString();
        return abTestService.assign(id, currentUserId);
    }

    @Operation(summary = "查询分流结果", description = "查询指定用户在指定实验中的变体分配。")
    @GetMapping("/{id}/assignments/{userId}")
    public AbTestAssignment getAssignment(@Parameter(description = "实验 ID") @PathVariable Long id,
                                          @Parameter(description = "用户标识") @PathVariable String userId) {
        OwnershipGuard.requireSelfOrThrow(userId);
        return abTestService.getAssignment(id, userId);
    }
}
