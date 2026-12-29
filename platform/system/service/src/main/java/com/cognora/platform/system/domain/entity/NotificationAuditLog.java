package com.cognora.platform.system.domain.entity;

import com.baomidou.mybatisplus.annotation.*;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.Getter;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;

/**
 * 通知发送审计表
 *
 * @author Deng
 * @since 2025-12-15
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@TableName(value = "sys_notification_audit", autoResultMap = true)
public class NotificationAuditLog {

    /** 主键 ID。 */
    @TableId(value = "id", type = IdType.ASSIGN_UUID)
    private UUID id;

    /** 业务关联 ID，指向触发本次通知的业务对象。 */
    @TableField("reference_id")
    private String referenceId;

    /** 接收用户 ID（跨库关联 db_user.sys_user）。 */
    @TableField("user_id")
    private UUID userId;

    /** 通知渠道：EMAIL、SMS、WECHAT、DINGTALK、FEISHU、PUSH。 */
    @TableField("channel")
    private String channel;

    /** 发送状态：PENDING、SENT、FAILED、CANCELLED。 */
    @TableField("status")
    private String status;

    /** 通知标题。 */
    @TableField("subject")
    private String subject;

    /** 接收人用户名。 */
    @TableField("username")
    private String username;

    /** 接收人邮箱。 */
    @TableField("email")
    private String email;

    /** 接收人手机号。 */
    @TableField("phone")
    private String phone;

    /** 通知模板编码。 */
    @TableField("template_code")
    private String templateCode;

    /** 通知正文。 */
    @TableField("content")
    private String content;

    /** 模板变量（JSONB 格式）。 */
    @TableField(value = "variables", typeHandler = JacksonTypeHandler.class)
    private Map<String, Object> variables;

    /** 发送失败时记录的错误信息。 */
    @TableField("error_message")
    private String errorMessage;

    /** 已重试次数。 */
    @TableField("retry_count")
    private Integer retryCount;

    /** 最大重试次数。 */
    @TableField("max_retries")
    private Integer maxRetries;

    /** 下次重试时间。 */
    @TableField("next_retry_time")
    private LocalDateTime nextRetryTime;

    /** 发送完成时间。 */
    @TableField("sent_at")
    private LocalDateTime sentAt;

    /** 审计记录创建时间。 */
    @TableField(value = "created_at", fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    // ==================== 冗余字段 ====================

    /** 冗余字段：接收人真实姓名。 */
    @TableField("real_name")
    private String realName;

    /**
     * 通知渠道枚举
     */
    @Getter
    public enum Channel {
        EMAIL("EMAIL", "Email"),
        SMS("SMS", "SMS"),
        WECHAT("WECHAT", "WeChat"),
        DINGTALK("DINGTALK", "DingTalk"),
        FEISHU("FEISHU", "Feishu"),
        PUSH("PUSH", "Push");

        /** 持久化的渠道编码。 */
        private final String code;

        /** 渠道显示名称。 */
        private final String desc;

        Channel(String code, String desc) {
            this.code = code;
            this.desc = desc;
        }
    }

    /**
     * 发送状态枚�?
     */
    @Getter
    public enum Status {
        PENDING("PENDING", "Pending"),
        SENT("SENT", "Sent"),
        FAILED("FAILED", "Failed"),
        CANCELLED("CANCELLED", "Cancelled");

        /** 持久化的状态编码。 */
        private final String code;

        /** 状态显示名称。 */
        private final String desc;

        Status(String code, String desc) {
            this.code = code;
            this.desc = desc;
        }
    }
}