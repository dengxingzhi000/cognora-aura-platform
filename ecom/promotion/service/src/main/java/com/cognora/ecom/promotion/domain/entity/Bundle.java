package com.cognora.ecom.promotion.domain.entity;

import com.baomidou.mybatisplus.annotation.*;
import com.cognora.platform.common.domain.TenantId;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 组合套餐（pro_bundle）：N 件商品按整体折扣销售。
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("pro_bundle")
public class Bundle {

    @TableField(value = "tenant_id", fill = FieldFill.INSERT)
    private TenantId tenantId;

    @TableId(value = "id", type = IdType.ASSIGN_ID)
    private Long id;

    @TableField("bundle_name")
    private String bundleName;

    @TableField("bundle_type")
    private String bundleType;

    @TableField("discount_type")
    private String discountType;

    @TableField("discount_value")
    private BigDecimal discountValue;

    @TableField("min_quantity")
    private Integer minQuantity;

    @TableField("status")
    private Integer status;

    @TableField("created_at")
    private LocalDateTime createdAt;
}
