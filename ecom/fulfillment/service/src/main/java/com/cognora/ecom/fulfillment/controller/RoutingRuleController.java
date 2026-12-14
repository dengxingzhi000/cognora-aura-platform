package com.cognora.ecom.fulfillment.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.cognora.ecom.fulfillment.domain.entity.RoutingRule;
import com.cognora.ecom.fulfillment.service.IRoutingRuleService;
import com.cognora.platform.common.log.annotation.AuditLog;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RequiredArgsConstructor
@Slf4j
@RestController
@RequestMapping("/api/v1/fulfillments/routing-rules")
@Tag(name = "仓库路由规则", description = "履约仓路由规则的维护与试算接口。")
public class RoutingRuleController {

    private final IRoutingRuleService routingRuleService;

    @Operation(summary = "分页查询路由规则", description = "按规则类型与状态分页查询路由规则，按优先级升序。")
    @GetMapping("/page")
    @PreAuthorize("hasAuthority('fulfillment:routing:page')")
    public Page<RoutingRule> page(@RequestParam(defaultValue = "1") int page,
                                  @RequestParam(defaultValue = "20") int size,
                                  @Parameter(description = "规则类型") @RequestParam(required = false) String ruleType,
                                  @Parameter(description = "状态：1-生效，0-停用") @RequestParam(required = false) Integer status) {
        return routingRuleService.pageQuery(page, size, ruleType, status);
    }

    @Operation(summary = "查询生效规则", description = "列出当前生效的路由规则，按优先级升序。")
    @GetMapping("/active")
    @PreAuthorize("hasAuthority('fulfillment:routing:list-active')")
    public List<RoutingRule> active() {
        return routingRuleService.listActive();
    }

    @Operation(summary = "新建路由规则", description = "登记一条仓库路由规则。")
    @PostMapping
    @PreAuthorize("hasAuthority('fulfillment:routing:create')")
    @AuditLog(operation = "新建仓库路由规则", businessType = "FULFILLMENT", riskLevel = 3)
    public RoutingRule create(@RequestBody RoutingRule rule) {
        log.info("[API] Create routing rule: name={}", rule.getRuleName());
        return routingRuleService.createRule(rule);
    }

    @Operation(summary = "更新路由规则", description = "更新规则名称、条件、优先级与目标仓库。")
    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('fulfillment:routing:update')")
    @AuditLog(operation = "更新仓库路由规则", businessType = "FULFILLMENT", riskLevel = 3)
    public RoutingRule update(@Parameter(description = "规则 ID") @PathVariable Long id,
                              @RequestBody RoutingRule patch) {
        return routingRuleService.updateRule(id, patch);
    }

    @Operation(summary = "删除路由规则", description = "删除指定路由规则。")
    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('fulfillment:routing:delete')")
    @AuditLog(operation = "删除仓库路由规则", businessType = "FULFILLMENT", riskLevel = 3)
    public boolean delete(@Parameter(description = "规则 ID") @PathVariable Long id) {
        routingRuleService.removeRule(id);
        return true;
    }

    @Operation(summary = "路由试算", description = "按优先级升序对生效规则逐条求值 conditions_json，返回第一条命中的规则与目标仓库。")
    @PostMapping("/resolve")
    @PreAuthorize("hasAuthority('fulfillment:routing:resolve')")
    public Map<String, Object> resolve(@RequestBody(required = false) Map<String, Object> context) {
        RoutingRule matched = routingRuleService.resolveRule(context).orElse(null);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("matched", matched != null);
        result.put("ruleId", matched == null ? null : matched.getId());
        result.put("ruleName", matched == null ? null : matched.getRuleName());
        result.put("warehouseId", matched == null || matched.getWarehouseId() == null
                ? "" : matched.getWarehouseId());
        return result;
    }
}
