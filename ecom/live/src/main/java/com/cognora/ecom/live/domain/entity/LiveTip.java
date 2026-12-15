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
 * 直播打赏流水（live_tip）。
 *
 * <p>创建时先在 ecom-payment 建支付单并落 PENDING；只有支付服务验签回调后
 * 通过内部 HMAC 通道调用本服务的 paid 端点，才会转为 PAID 并累计房间收益。</p>
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("live_tip")
public class LiveTip {

    @TableField(value = "tenant_id", fill = FieldFill.INSERT)
    private TenantId tenantId;

    @TableId(value = "id", type = IdType.ASSIGN_ID)
    @JsonSerialize(using = ToStringSerializer.class)
    private Long id;

    @TableField("tip_no")
    private String tipNo;

    @TableField("room_id")
    @JsonSerialize(using = ToStringSerializer.class)
    private Long roomId;

    @TableField("gift_id")
    @JsonSerialize(using = ToStringSerializer.class)
    private Long giftId;

    @TableField("gift_name")
    private String giftName;

    @TableField("user_id")
    private String userId;

    @TableField("quantity")
    private Integer quantity;

    @TableField("amount")
    private BigDecimal amount;

    @TableField("status")
    private String status;

    @TableField("payment_no")
    private String paymentNo;

    @TableField("payment_channel")
    private String paymentChannel;

    @TableField("transaction_id")
    private String transactionId;

    @TableField("idempotency_key")
    private String idempotencyKey;

    @TableField("message")
    private String message;

    @TableField("created_at")
    private LocalDateTime createdAt;

    @TableField("paid_at")
    private LocalDateTime paidAt;
}
