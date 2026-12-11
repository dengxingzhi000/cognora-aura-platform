package com.cognora.ecom.ordercenter.domain.entity;

import com.baomidou.mybatisplus.annotation.*;
import com.cognora.platform.common.domain.TenantId;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

import java.time.LocalDateTime;

/**
 * 订单物流记录（oc_order_logistics）：一个订单可有多段运单（拆包裹）。
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("oc_order_logistics")
public class OcOrderLogistics {

    @TableField(value = "tenant_id", fill = FieldFill.INSERT)
    private TenantId tenantId;

    @TableId(value = "id", type = IdType.ASSIGN_ID)
    private Long id;

    @TableField("order_no")
    private String orderNo;

    @TableField("logistics_no")
    private String logisticsNo;

    @TableField("carrier")
    private String carrier;

    @TableField("tracking_no")
    private String trackingNo;

    @TableField("status")
    private Integer status;

    @TableField("shipped_at")
    private LocalDateTime shippedAt;

    @TableField("delivered_at")
    private LocalDateTime deliveredAt;

    @TableField("created_at")
    private LocalDateTime createdAt;
}
