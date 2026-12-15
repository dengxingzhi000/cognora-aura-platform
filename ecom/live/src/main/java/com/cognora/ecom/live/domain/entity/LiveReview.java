package com.cognora.ecom.live.domain.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
import com.cognora.platform.common.domain.TenantId;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 直播评价（live_review）。
 *
 * <p>直播结束或观看过程中，用户可对直播间打分并留言；默认进入 PENDING，
 * 审核通过后才对外展示并计入直播间评分。</p>
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName(value = "live_review", autoResultMap = true)
public class LiveReview {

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

    @TableField("order_no")
    private String orderNo;

    @TableField("product_id")
    @JsonSerialize(using = ToStringSerializer.class)
    private Long productId;

    @TableField("rating")
    private Integer rating;

    @TableField("content")
    private String content;

    @TableField(value = "images_json", typeHandler = JacksonTypeHandler.class)
    private List<String> images;

    @TableField("is_anonymous")
    private Boolean anonymous;

    @TableField("status")
    private String status;

    @TableField("reject_reason")
    private String rejectReason;

    @TableField("reply_content")
    private String replyContent;

    @TableField("replied_at")
    private LocalDateTime repliedAt;

    @TableField("created_at")
    private LocalDateTime createdAt;
}
