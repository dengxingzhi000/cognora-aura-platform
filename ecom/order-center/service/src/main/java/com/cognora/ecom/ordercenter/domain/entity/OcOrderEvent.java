package com.cognora.ecom.ordercenter.domain.entity;

import com.baomidou.mybatisplus.annotation.*;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
import com.cognora.platform.common.domain.TenantId;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * 订单事件（oc_order_event）：事件溯源表，event_id 全局唯一用于幂等。
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName(value = "oc_order_event", autoResultMap = true)
public class OcOrderEvent {

    @TableField(value = "tenant_id", fill = FieldFill.INSERT)
    private TenantId tenantId;

    @TableId(value = "id", type = IdType.ASSIGN_ID)
    private Long id;

    @TableField("event_id")
    private String eventId;

    @TableField("order_no")
    private String orderNo;

    @TableField("event_type")
    private String eventType;

    @TableField(value = "event_data_json", typeHandler = JacksonTypeHandler.class)
    private Map<String, Object> eventDataJson;

    @TableField("version")
    private Integer version;

    @TableField("created_at")
    private LocalDateTime createdAt;
}
