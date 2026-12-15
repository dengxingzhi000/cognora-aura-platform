package com.cognora.ecom.live.domain.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.cognora.platform.common.domain.TenantId;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 直播间商品链接（live_product），即「小黄车」里的一个商品位。
 *
 * <p>只保存直播讲解需要的最小快照（名称/价格/库存/主图），商品主数据仍在
 * platform-product；同一 {@code pinned=true} 的商品表示「正在讲解」。</p>
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("live_product")
public class LiveProduct {

    @TableField(value = "tenant_id", fill = FieldFill.INSERT)
    private TenantId tenantId;

    @TableId(value = "id", type = IdType.ASSIGN_ID)
    @JsonSerialize(using = ToStringSerializer.class)
    private Long id;

    @TableField("room_id")
    @JsonSerialize(using = ToStringSerializer.class)
    private Long roomId;

    @TableField("product_id")
    @JsonSerialize(using = ToStringSerializer.class)
    private Long productId;

    @TableField("sku_id")
    @JsonSerialize(using = ToStringSerializer.class)
    private Long skuId;

    @TableField("product_name")
    private String productName;

    @TableField("sku_name")
    private String skuName;

    @TableField("image_url")
    private String imageUrl;

    @TableField("price")
    private BigDecimal price;

    @TableField("original_price")
    private BigDecimal originalPrice;

    @TableField("stock")
    private Integer stock;

    @TableField("sort_order")
    private Integer sortOrder;

    @TableField("status")
    private String status;

    @TableField("pinned")
    private Boolean pinned;

    @TableField("click_count")
    private Long clickCount;

    @TableField("sold_count")
    private Integer soldCount;

    @TableField("created_at")
    private LocalDateTime createdAt;

    @TableField("updated_at")
    private LocalDateTime updatedAt;
}
