package com.cognora.ecom.fulfillment.domain.entity;

import com.baomidou.mybatisplus.annotation.*;
import com.cognora.platform.common.domain.TenantId;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

import java.time.LocalDateTime;

/**
 * 代销（dropship）配置（ful_dropship_config）：供应商直发的商品与时效约定。
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("ful_dropship_config")
public class DropshipConfig {

    @TableField(value = "tenant_id", fill = FieldFill.INSERT)
    private TenantId tenantId;

    @TableId(value = "id", type = IdType.ASSIGN_ID)
    private Long id;

    @TableField("supplier_id")
    private Long supplierId;

    @TableField("product_id")
    private Long productId;

    @TableField("min_quantity")
    private Integer minQuantity;

    @TableField("lead_time")
    private Integer leadTime;

    @TableField("shipping_method")
    private String shippingMethod;

    @TableField("status")
    private Integer status;

    @TableField("created_at")
    private LocalDateTime createdAt;
}
