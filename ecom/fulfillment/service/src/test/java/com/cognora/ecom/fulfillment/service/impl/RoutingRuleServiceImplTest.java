package com.cognora.ecom.fulfillment.service.impl;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.cognora.ecom.fulfillment.domain.entity.RoutingRule;
import com.cognora.ecom.fulfillment.mapper.RoutingRuleMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RoutingRuleServiceImplTest {

    @Mock
    private RoutingRuleMapper routingRuleMapper;

    private RoutingRuleServiceImpl routingRuleService;

    @BeforeEach
    void setUp() {
        routingRuleService = new RoutingRuleServiceImpl();
        ReflectionTestUtils.setField(routingRuleService, "baseMapper", routingRuleMapper);
    }

    @Test
    void resolvePicksFirstRuleWhoseConditionsMatch() {
        RoutingRule southOnly = new RoutingRule()
                .setId(1L)
                .setRuleName("华东优先")
                .setPriority(1)
                .setWarehouseId(1001L)
                .setConditionsJson(Map.of("province", "SH"));
        RoutingRule nationwide = new RoutingRule()
                .setId(2L)
                .setRuleName("全国兜底")
                .setPriority(2)
                .setWarehouseId(1002L)
                .setConditionsJson(Map.of());
        when(routingRuleMapper.selectList(any(Wrapper.class)))
                .thenReturn(List.of(southOnly, nationwide));

        RoutingRule matched = routingRuleService.resolveRule(Map.of("province", "GD")).orElseThrow();

        assertEquals(2L, matched.getId());
        assertEquals(1002L, routingRuleService.resolveWarehouse(Map.of("province", "GD")));
        assertEquals(1001L, routingRuleService.resolveWarehouse(Map.of("province", "SH")));
    }

    @Test
    void resolveSkipsRuleWithoutTargetWarehouse() {
        RoutingRule noWarehouse = new RoutingRule()
                .setId(1L)
                .setPriority(1)
                .setWarehouseId(null)
                .setConditionsJson(Map.of());
        when(routingRuleMapper.selectList(any(Wrapper.class))).thenReturn(List.of(noWarehouse));

        assertTrue(routingRuleService.resolveRule(Map.of()).isEmpty());
        assertNull(routingRuleService.resolveWarehouse(Map.of()));
    }

    @Test
    void resolveReturnsEmptyWhenNoRuleMatches() {
        RoutingRule rule = new RoutingRule()
                .setId(1L)
                .setPriority(1)
                .setWarehouseId(1001L)
                .setConditionsJson(Map.of("province", "GD"));
        when(routingRuleMapper.selectList(any(Wrapper.class))).thenReturn(List.of(rule));

        assertFalse(routingRuleService.resolveRule(Map.of("province", "BJ")).isPresent());
    }
}
