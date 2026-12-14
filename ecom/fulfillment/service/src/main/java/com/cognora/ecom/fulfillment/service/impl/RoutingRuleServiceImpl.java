package com.cognora.ecom.fulfillment.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.cognora.ecom.fulfillment.domain.entity.RoutingRule;
import com.cognora.ecom.fulfillment.mapper.RoutingRuleMapper;
import com.cognora.ecom.fulfillment.service.IRoutingRuleService;
import com.cognora.ecom.fulfillment.service.support.RoutingConditionEvaluator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@RequiredArgsConstructor
@Slf4j
@Service
public class RoutingRuleServiceImpl extends ServiceImpl<RoutingRuleMapper, RoutingRule>
        implements IRoutingRuleService {

    @Override
    public Page<RoutingRule> pageQuery(int page, int size, String ruleType, Integer status) {
        LambdaQueryWrapper<RoutingRule> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(StringUtils.hasText(ruleType), RoutingRule::getRuleType, ruleType)
                .eq(status != null, RoutingRule::getStatus, status)
                .orderByAsc(RoutingRule::getPriority);
        return page(new Page<>(page, size), wrapper);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public RoutingRule createRule(RoutingRule rule) {
        if (rule.getCreatedAt() == null) {
            rule.setCreatedAt(LocalDateTime.now());
        }
        if (rule.getStatus() == null) {
            rule.setStatus(1);
        }
        if (rule.getPriority() == null) {
            rule.setPriority(0);
        }
        save(rule);
        log.info("Routing rule created: id={}, priority={}", rule.getId(), rule.getPriority());
        return rule;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public RoutingRule updateRule(Long id, RoutingRule patch) {
        RoutingRule rule = getById(id);
        if (rule == null) {
            throw new IllegalArgumentException("Routing rule not found: " + id);
        }
        if (StringUtils.hasText(patch.getRuleName())) {
            rule.setRuleName(patch.getRuleName());
        }
        if (patch.getRuleType() != null) {
            rule.setRuleType(patch.getRuleType());
        }
        if (patch.getConditionsJson() != null) {
            rule.setConditionsJson(patch.getConditionsJson());
        }
        if (patch.getPriority() != null) {
            rule.setPriority(patch.getPriority());
        }
        if (patch.getWarehouseId() != null) {
            rule.setWarehouseId(patch.getWarehouseId());
        }
        if (patch.getStatus() != null) {
            rule.setStatus(patch.getStatus());
        }
        updateById(rule);
        return rule;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void removeRule(Long id) {
        removeById(id);
    }

    @Override
    public List<RoutingRule> listActive() {
        return list(new LambdaQueryWrapper<RoutingRule>()
                .eq(RoutingRule::getStatus, 1)
                .orderByAsc(RoutingRule::getPriority));
    }

    @Override
    public Optional<RoutingRule> resolveRule(Map<String, Object> context) {
        List<RoutingRule> rules = listActive();
        for (RoutingRule rule : rules) {
            if (rule.getWarehouseId() != null
                    && RoutingConditionEvaluator.matches(rule.getConditionsJson(), context)) {
                log.info("Routing rule matched: id={}, priority={}, warehouseId={}",
                        rule.getId(), rule.getPriority(), rule.getWarehouseId());
                return Optional.of(rule);
            }
        }
        log.info("No routing rule matched the context keys: {}",
                context == null ? "[]" : context.keySet());
        return Optional.empty();
    }

    @Override
    public Long resolveWarehouse(Map<String, Object> context) {
        return resolveRule(context).map(RoutingRule::getWarehouseId).orElse(null);
    }
}
