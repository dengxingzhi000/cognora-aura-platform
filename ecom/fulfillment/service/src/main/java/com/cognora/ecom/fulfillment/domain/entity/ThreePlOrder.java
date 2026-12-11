package com.cognora.ecom.fulfillment.domain.entity;

import com.baomidou.mybatisplus.annotation.*;
import com.cognora.platform.common.domain.TenantId;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 三方物流委托单（ful_3pl_order）：履约单在 3PL 侧的对应单。
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("ful_3pl_order")
public class ThreePlOrder {

    @TableField(value = "tenant_id", fill = FieldFill.INSERT)
    private TenantId tenantId;

    @TableId(value = "id", type = IdType.ASSIGN_ID)
    private Long id;

    @TableField("fulfillment_no")
    private String fulfillmentNo;

    @TableField("provider_id")
    private Long providerId;

    @TableField("provider_order_no")
    private String providerOrderNo;

    @TableField("service_type")
    private String serviceType;

    @TableField("estimated_fee")
    private BigDecimal estimatedFee;

    @TableField("actual_fee")
    private BigDecimal actualFee;

    @TableField("status")
    private Integer status;

    @TableField("created_at")
    private LocalDateTime createdAt;

    @TableField("updated_at")
    private LocalDateTime updatedAt;
}
