package com.cognora.ecom.ordercenter.domain.entity;

import com.baomidou.mybatisplus.annotation.*;
import com.cognora.platform.common.domain.TenantId;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

import java.time.LocalDateTime;

/**
 * 拆单记录（oc_order_split）：父单拆分出的子单关系。
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("oc_order_split")
public class OcOrderSplit {

    @TableField(value = "tenant_id", fill = FieldFill.INSERT)
    private TenantId tenantId;

    @TableId(value = "id", type = IdType.ASSIGN_ID)
    private Long id;

    @TableField("parent_order_no")
    private String parentOrderNo;

    @TableField("child_order_no")
    private String childOrderNo;

    @TableField("split_type")
    private String splitType;

    @TableField("split_reason")
    private String splitReason;

    @TableField("created_at")
    private LocalDateTime createdAt;
}
