package com.cognora.ecom.promotion.domain.entity;

import com.baomidou.mybatisplus.annotation.*;
import com.cognora.platform.common.domain.TenantId;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

/**
 * 套餐明细（pro_bundle_item）。
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("pro_bundle_item")
public class BundleItem {

    @TableField(value = "tenant_id", fill = FieldFill.INSERT)
    private TenantId tenantId;

    @TableId(value = "id", type = IdType.ASSIGN_ID)
    private Long id;

    @TableField("bundle_id")
    private Long bundleId;

    @TableField("product_id")
    private Long productId;

    @TableField("sku_id")
    private Long skuId;

    @TableField("quantity")
    private Integer quantity;

    @TableField("is_required")
    private Boolean isRequired;
}
