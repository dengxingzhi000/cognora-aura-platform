package com.cognora.ecom.fulfillment.domain.entity;

import com.baomidou.mybatisplus.annotation.*;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
import com.cognora.platform.common.domain.TenantId;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * 仓库路由规则（ful_routing_rule）：按条件与优先级决定履约仓。
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName(value = "ful_routing_rule", autoResultMap = true)
public class RoutingRule {

    @TableField(value = "tenant_id", fill = FieldFill.INSERT)
    private TenantId tenantId;

    @TableId(value = "id", type = IdType.ASSIGN_ID)
    private Long id;

    @TableField("rule_name")
    private String ruleName;

    @TableField("rule_type")
    private String ruleType;

    @TableField(value = "conditions_json", typeHandler = JacksonTypeHandler.class)
    private Map<String, Object> conditionsJson;

    @TableField("priority")
    private Integer priority;

    @TableField("warehouse_id")
    private Long warehouseId;

    @TableField("status")
    private Integer status;

    @TableField("created_at")
    private LocalDateTime createdAt;
}
