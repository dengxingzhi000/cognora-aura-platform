package com.cognora.ecom.fulfillment.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.IService;
import com.cognora.ecom.fulfillment.domain.entity.RoutingRule;

import java.util.List;
import java.util.Map;

public interface IRoutingRuleService extends IService<RoutingRule> {

    Page<RoutingRule> pageQuery(int page, int size, String ruleType, Integer status);

    RoutingRule createRule(RoutingRule rule);

    RoutingRule updateRule(Long id, RoutingRule patch);

    void removeRule(Long id);

    List<RoutingRule> listActive();

    /**
     * 取优先级最高的生效规则所指向的仓库；仅按优先级排序，不做条件表达式求值
     * （条件 JSON 的求值留给后续路由引擎）。
     */
    Long resolveWarehouse(Map<String, Object> context);
}
