package com.cognora.ecom.mall.domain.entity;

import com.baomidou.mybatisplus.annotation.*;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
import com.cognora.platform.common.domain.TenantId;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 卖家店铺（mall_seller_shop）。
 *
 * <p>一个卖家可开多个店铺，店铺是商品展示与评价回复的经营主体。</p>
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName(value = "mall_seller_shop", autoResultMap = true)
public class SellerShop {

    @TableField(value = "tenant_id", fill = FieldFill.INSERT)
    private TenantId tenantId;

    @TableId(value = "id", type = IdType.ASSIGN_ID)
    private Long id;

    @TableField("seller_id")
    private Long sellerId;

    @TableField("shop_name")
    private String shopName;

    @TableField("shop_logo")
    private String shopLogo;

    @TableField("shop_description")
    private String shopDescription;

    @TableField(value = "category_ids", typeHandler = JacksonTypeHandler.class)
    private List<Long> categoryIds;

    @TableField("status")
    private Integer status;

    @TableField("created_at")
    private LocalDateTime createdAt;
}
