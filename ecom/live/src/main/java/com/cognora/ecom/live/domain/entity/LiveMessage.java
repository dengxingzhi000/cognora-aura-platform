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

import java.time.LocalDateTime;

/**
 * 直播互动消息（live_message）：弹幕、礼物提示、商品讲解提示。
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("live_message")
public class LiveMessage {

    @TableField(value = "tenant_id", fill = FieldFill.INSERT)
    private TenantId tenantId;

    @TableId(value = "id", type = IdType.ASSIGN_ID)
    @JsonSerialize(using = ToStringSerializer.class)
    private Long id;

    @TableField("room_id")
    @JsonSerialize(using = ToStringSerializer.class)
    private Long roomId;

    @TableField("user_id")
    private String userId;

    @TableField("nickname")
    private String nickname;

    @TableField("content")
    private String content;

    @TableField("type")
    private String type;

    @TableField("product_id")
    @JsonSerialize(using = ToStringSerializer.class)
    private Long productId;

    @TableField("created_at")
    private LocalDateTime createdAt;
}
