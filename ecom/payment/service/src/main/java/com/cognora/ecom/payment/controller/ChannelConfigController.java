package com.cognora.ecom.payment.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.cognora.ecom.payment.domain.entity.ChannelConfig;
import com.cognora.ecom.payment.service.IChannelConfigService;
import com.cognora.platform.common.log.annotation.AuditLog;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RequiredArgsConstructor
@Slf4j
@RestController
@RequestMapping("/api/v1/payment-channels")
@Tag(name = "支付渠道配置", description = "渠道商户号、密钥与回调地址的维护接口；密钥不回显。")
public class ChannelConfigController {

    private final IChannelConfigService channelConfigService;

    @Operation(summary = "分页查询渠道配置", description = "按渠道名与状态分页查询支付渠道配置，返回体中不含密钥。")
    @GetMapping("/page")
    @PreAuthorize("hasAuthority('payment:channel:page')")
    public Page<ChannelConfig> page(@RequestParam(defaultValue = "1") int page,
                                    @RequestParam(defaultValue = "20") int size,
                                    @Parameter(description = "渠道名") @RequestParam(required = false) String channelName,
                                    @Parameter(description = "状态：1-启用，0-停用") @RequestParam(required = false) Integer status) {
        return channelConfigService.pageQuery(page, size, channelName, status);
    }

    @Operation(summary = "查询渠道配置", description = "按 ID 获取渠道配置，返回体中不含密钥。")
    @GetMapping("/detail/{id}")
    @PreAuthorize("hasAuthority('payment:channel:view')")
    public ChannelConfig get(@Parameter(description = "配置 ID") @PathVariable Long id) {
        return channelConfigService.getById(id);
    }

    @Operation(summary = "新建渠道配置", description = "登记一个支付渠道的商户号与密钥。")
    @PostMapping
    @PreAuthorize("hasAuthority('payment:channel:create')")
    @AuditLog(operation = "新建支付渠道配置", businessType = "PAYMENT", riskLevel = 4)
    public ChannelConfig create(@RequestBody ChannelConfig config) {
        log.info("[API] Create payment channel: channel={}", config.getChannelName());
        return channelConfigService.createChannel(config);
    }

    @Operation(summary = "更新渠道配置", description = "更新渠道配置；请求中未提供的密钥字段保持原值。")
    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('payment:channel:update')")
    @AuditLog(operation = "更新支付渠道配置", businessType = "PAYMENT", riskLevel = 4)
    public ChannelConfig update(@Parameter(description = "配置 ID") @PathVariable Long id,
                                @RequestBody ChannelConfig patch) {
        return channelConfigService.updateChannel(id, patch);
    }

    @Operation(summary = "删除渠道配置", description = "删除指定支付渠道配置。")
    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('payment:channel:delete')")
    @AuditLog(operation = "删除支付渠道配置", businessType = "PAYMENT", riskLevel = 4)
    public boolean delete(@Parameter(description = "配置 ID") @PathVariable Long id) {
        channelConfigService.removeChannel(id);
        return true;
    }
}
