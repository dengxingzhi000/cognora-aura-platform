package com.cognora.ecom.payment.domain.entity;

import com.baomidou.mybatisplus.annotation.*;
import com.cognora.platform.common.domain.TenantId;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 渠道对账汇总（pay_reconciliation）：按日期 + 渠道记录总量与差异。
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("pay_reconciliation")
public class Reconciliation {

    @TableField(value = "tenant_id", fill = FieldFill.INSERT)
    private TenantId tenantId;

    @TableId(value = "id", type = IdType.ASSIGN_ID)
    private Long id;

    @TableField("recon_date")
    private LocalDate reconDate;

    @TableField("channel")
    private String channel;

    @TableField("total_count")
    private Integer totalCount;

    @TableField("total_amount")
    private BigDecimal totalAmount;

    @TableField("success_count")
    private Integer successCount;

    @TableField("success_amount")
    private BigDecimal successAmount;

    @TableField("diff_count")
    private Integer diffCount;

    @TableField("diff_amount")
    private BigDecimal diffAmount;

    @TableField("status")
    private Integer status;

    @TableField("created_at")
    private LocalDateTime createdAt;
}
