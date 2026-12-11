package com.cognora.ecom.mall.domain.entity;

import com.baomidou.mybatisplus.annotation.*;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
import com.cognora.platform.common.domain.TenantId;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 商城商品展示位（mall_product_display）。
 *
 * <p>为前台列表/详情做的反规范化副本：标题、主图、价格区间与销量/评分聚合。
 * 商品主数据仍在 platform-product，这里只保存展示需要的最小字段。</p>
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName(value = "mall_product_display", autoResultMap = true)
public class ProductDisplay {

    @TableField(value = "tenant_id", fill = FieldFill.INSERT)
    private TenantId tenantId;

    @TableId(value = "id", type = IdType.ASSIGN_ID)
    private Long id;

    @TableField("product_id")
    private Long productId;

    @TableField("seller_id")
    private Long sellerId;

    @TableField("title")
    private String title;

    @TableField("subtitle")
    private String subtitle;

    @TableField("main_image")
    private String mainImage;

    @TableField(value = "images_json", typeHandler = JacksonTypeHandler.class)
    private List<String> imagesJson;

    @TableField("price_range")
    private String priceRange;

    @TableField("sales_count")
    private Integer salesCount;

    @TableField("review_count")
    private Integer reviewCount;

    @TableField("rating")
    private BigDecimal rating;

    @TableField("status")
    private Integer status;

    @TableField("created_at")
    private LocalDateTime createdAt;
}
