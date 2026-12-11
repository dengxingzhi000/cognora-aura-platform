package com.cognora.ecom.promotion.domain.entity;

import com.baomidou.mybatisplus.annotation.*;
import com.cognora.platform.common.domain.TenantId;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 推荐曝光日志（pro_recommendation_log）：记录曝光位、分数与是否点击，供推荐效果分析。
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("pro_recommendation_log")
public class RecommendationLog {

    @TableField(value = "tenant_id", fill = FieldFill.INSERT)
    private TenantId tenantId;

    @TableId(value = "id", type = IdType.ASSIGN_ID)
    private Long id;

    @TableField("user_id")
    private String userId;

    @TableField("product_id")
    private Long productId;

    @TableField("recommendation_type")
    private String recommendationType;

    @TableField("score")
    private BigDecimal score;

    @TableField("position")
    private Integer position;

    @TableField("clicked")
    private Boolean clicked;

    @TableField("created_at")
    private LocalDateTime createdAt;
}
