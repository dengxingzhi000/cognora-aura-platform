package com.cognora.ecom.ordercenter.domain.entity;

import com.baomidou.mybatisplus.annotation.*;
import com.cognora.platform.common.domain.TenantId;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

import java.time.LocalDateTime;

/**
 * 订单状态流转历史（oc_order_state_history）：状态机每次迁移追加一条。
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("oc_order_state_history")
public class OcOrderStateHistory {

    @TableField(value = "tenant_id", fill = FieldFill.INSERT)
    private TenantId tenantId;

    @TableId(value = "id", type = IdType.ASSIGN_ID)
    private Long id;

    @TableField("order_no")
    private String orderNo;

    @TableField("from_state")
    private String fromState;

    @TableField("to_state")
    private String toState;

    @TableField("operator")
    private String operator;

    @TableField("reason")
    private String reason;

    @TableField("created_at")
    private LocalDateTime createdAt;
}
