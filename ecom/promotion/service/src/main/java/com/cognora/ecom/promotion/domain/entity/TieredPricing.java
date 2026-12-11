package com.cognora.ecom.promotion.domain.entity;

import com.baomidou.mybatisplus.annotation.*;
import com.cognora.platform.common.domain.TenantId;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

import java.math.BigDecimal;

/**
 * 阶梯价（pro_tiered_pricing）：按购买数量区间给出单价或折扣率。
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("pro_tiered_pricing")
public class TieredPricing {

    @TableField(value = "tenant_id", fill = FieldFill.INSERT)
    private TenantId tenantId;

    @TableId(value = "id", type = IdType.ASSIGN_ID)
    private Long id;

    @TableField("activity_id")
    private Long activityId;

    @TableField("product_id")
    private Long productId;

    @TableField("min_quantity")
    private Integer minQuantity;

    @TableField("max_quantity")
    private Integer maxQuantity;

    @TableField("unit_price")
    private BigDecimal unitPrice;

    @TableField("discount_rate")
    private BigDecimal discountRate;
}
