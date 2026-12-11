package com.cognora.ecom.payment.domain.entity;

import com.baomidou.mybatisplus.annotation.*;
import com.cognora.platform.common.domain.TenantId;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

import java.time.LocalDateTime;

/**
 * 支付渠道配置（pay_channel_config）。
 *
 * <p>密钥类字段只允许写入、不回显：{@code WRITE_ONLY} 保证接口返回里没有明文。</p>
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("pay_channel_config")
public class ChannelConfig {

    @TableField(value = "tenant_id", fill = FieldFill.INSERT)
    private TenantId tenantId;

    @TableId(value = "id", type = IdType.ASSIGN_ID)
    private Long id;

    @TableField("channel_name")
    private String channelName;

    @TableField("channel_type")
    private String channelType;

    @TableField("app_id")
    private String appId;

    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    @TableField("app_secret")
    private String appSecret;

    @TableField("merchant_id")
    private String merchantId;

    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    @TableField("private_key")
    private String privateKey;

    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    @TableField("public_key")
    private String publicKey;

    @TableField("callback_url")
    private String callbackUrl;

    @TableField("status")
    private Integer status;

    @TableField("created_at")
    private LocalDateTime createdAt;
}
