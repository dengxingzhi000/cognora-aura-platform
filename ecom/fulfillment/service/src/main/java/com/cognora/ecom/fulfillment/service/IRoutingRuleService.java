package com.cognora.ecom.fulfillment.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.IService;
import com.cognora.ecom.fulfillment.domain.entity.RoutingRule;

import java.util.List;
import java.util.Map;
import java.util.Optional;

public interface IRoutingRuleService extends IService<RoutingRule> {

    Page<RoutingRule> pageQuery(int page, int size, String ruleType, Integer status);

    RoutingRule createRule(RoutingRule rule);

    RoutingRule updateRule(Long id, RoutingRule patch);

    void removeRule(Long id);

    List<RoutingRule> listActive();

    /**
     * 按优先级升序找出第一条「条件命中且配置了目标仓库」的生效规则。
     *
     * @param context 试算上下文，字段名与 {@code conditions_json} 对齐
     * @return 命中的规则；没有命中时返回 {@link Optional#empty()}
     */
    Optional<RoutingRule> resolveRule(Map<String, Object> context);

    /**
     * 路由试算：返回命中规则的目标仓库，没有命中时返回 {@code null}。
     */
    Long resolveWarehouse(Map<String, Object> context);
}
