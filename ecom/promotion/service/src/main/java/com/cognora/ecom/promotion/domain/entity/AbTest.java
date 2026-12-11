package com.cognora.ecom.promotion.domain.entity;

import com.baomidou.mybatisplus.annotation.*;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
import com.cognora.platform.common.domain.TenantId;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * A/B 实验（pro_ab_test）：变体定义与流量分配以 JSONB 保存。
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName(value = "pro_ab_test", autoResultMap = true)
public class AbTest {

    @TableField(value = "tenant_id", fill = FieldFill.INSERT)
    private TenantId tenantId;

    @TableId(value = "id", type = IdType.ASSIGN_ID)
    private Long id;

    @TableField("test_name")
    private String testName;

    @TableField("test_type")
    private String testType;

    @TableField(value = "variants_json", typeHandler = JacksonTypeHandler.class)
    private Map<String, Object> variantsJson;

    @TableField(value = "traffic_split", typeHandler = JacksonTypeHandler.class)
    private Map<String, Object> trafficSplit;

    @TableField("status")
    private Integer status;

    @TableField("start_time")
    private LocalDateTime startTime;

    @TableField("end_time")
    private LocalDateTime endTime;

    @TableField("created_at")
    private LocalDateTime createdAt;
}
