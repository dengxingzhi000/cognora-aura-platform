package com.cognora.ecom.promotion.domain.entity;

import com.baomidou.mybatisplus.annotation.*;
import com.cognora.platform.common.domain.TenantId;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

import java.time.LocalDateTime;

/**
 * A/B 实验分流记录（pro_ab_test_assignment）：(test_id, user_id) 唯一，保证同一用户命中同一变体。
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("pro_ab_test_assignment")
public class AbTestAssignment {

    @TableField(value = "tenant_id", fill = FieldFill.INSERT)
    private TenantId tenantId;

    @TableId(value = "id", type = IdType.ASSIGN_ID)
    private Long id;

    @TableField("test_id")
    private Long testId;

    @TableField("user_id")
    private String userId;

    @TableField("variant")
    private String variant;

    @TableField("assigned_at")
    private LocalDateTime assignedAt;
}
