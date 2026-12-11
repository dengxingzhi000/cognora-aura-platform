package com.cognora.ecom.fulfillment.domain.entity;

import com.baomidou.mybatisplus.annotation.*;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
import com.cognora.platform.common.domain.TenantId;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 三方物流（3PL）配置（ful_3pl_config）：服务商接口地址与凭据，密钥不回显。
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName(value = "ful_3pl_config", autoResultMap = true)
public class ThreePlConfig {

    @TableField(value = "tenant_id", fill = FieldFill.INSERT)
    private TenantId tenantId;

    @TableId(value = "id", type = IdType.ASSIGN_ID)
    private Long id;

    @TableField("provider_name")
    private String providerName;

    @TableField("provider_type")
    private String providerType;

    @TableField("api_url")
    private String apiUrl;

    @TableField("api_key")
    private String apiKey;

    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    @TableField("api_secret")
    private String apiSecret;

    @TableField(value = "supported_services", typeHandler = JacksonTypeHandler.class)
    private List<String> supportedServices;

    @TableField("status")
    private Integer status;

    @TableField("created_at")
    private LocalDateTime createdAt;
}
