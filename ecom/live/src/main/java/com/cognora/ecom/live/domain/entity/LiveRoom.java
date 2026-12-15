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
 * 直播间（live_room）。
 *
 * <p>状态流转：PENDING（待开播）→ LIVE（直播中）→ ENDED（已结束）。
 * 观看人数、点赞数、打赏汇总与评价聚合都冗余在房间行上，列表页不需要再聚合子表。</p>
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("live_room")
public class LiveRoom {

    @TableField(value = "tenant_id", fill = FieldFill.INSERT)
    private TenantId tenantId;

    @TableId(value = "id", type = IdType.ASSIGN_ID)
    @JsonSerialize(using = ToStringSerializer.class)
    private Long id;

    @TableField("room_no")
    private String roomNo;

    @TableField("title")
    private String title;

    @TableField("cover_url")
    private String coverUrl;

    @TableField("description")
    private String description;

    @TableField("anchor_id")
    private String anchorId;

    @TableField("anchor_name")
    private String anchorName;

    @TableField("status")
    private String status;

    @TableField("scheduled_start_at")
    private LocalDateTime scheduledStartAt;

    @TableField("started_at")
    private LocalDateTime startedAt;

    @TableField("ended_at")
    private LocalDateTime endedAt;

    @TableField("viewer_count")
    private Integer viewerCount;

    @TableField("peak_viewer_count")
    private Integer peakViewerCount;

    @TableField("like_count")
    private Long likeCount;

    @TableField("tip_total_amount")
    private BigDecimal tipTotalAmount;

    @TableField("tip_count")
    private Integer tipCount;

    @TableField("rating_avg")
    private BigDecimal ratingAvg;

    @TableField("review_count")
    private Integer reviewCount;

    @TableField("replay_url")
    private String replayUrl;

    @TableField("created_at")
    private LocalDateTime createdAt;

    @TableField("updated_at")
    private LocalDateTime updatedAt;
}
