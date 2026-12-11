package com.cognora.ecom.ordercenter.domain.entity;

import com.baomidou.mybatisplus.annotation.*;
import com.cognora.platform.common.domain.TenantId;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 订单支付记录（oc_order_payment）：订单侧看到的支付流水，与 ecom-payment 的支付单通过 payment_no 关联。
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("oc_order_payment")
public class OcOrderPayment {

    @TableField(value = "tenant_id", fill = FieldFill.INSERT)
    private TenantId tenantId;

    @TableId(value = "id", type = IdType.ASSIGN_ID)
    private Long id;

    @TableField("order_no")
    private String orderNo;

    @TableField("payment_no")
    private String paymentNo;

    @TableField("payment_method")
    private String paymentMethod;

    @TableField("amount")
    private BigDecimal amount;

    @TableField("status")
    private Integer status;

    @TableField("paid_at")
    private LocalDateTime paidAt;

    @TableField("created_at")
    private LocalDateTime createdAt;
}
