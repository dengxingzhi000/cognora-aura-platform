package com.cognora.platform.system.domain.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.experimental.Accessors;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * 用户角色关联�?- 支持临时角色授权
 *
 * @author Deng
 * @since 2025-12-15
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("sys_user_role")
public class SysUserRole {

    /** 关联 ID。 */
    @TableId(value = "id", type = IdType.ASSIGN_UUID)
    private UUID id;

    /** 所属租户 ID。 */
    @TableField(value = "tenant_id", fill = FieldFill.INSERT)
    private UUID tenantId;

    /** 用户 ID（跨库关联 db_user.sys_user）。 */
    private UUID userId;

    /** 角色 ID（外键关联 sys_role）。 */
    private UUID roleId;

    /** 生效时间；与 expireTime 同时为空表示永久授权。 */
    @TableField("effective_time")
    private LocalDateTime effectiveTime;

    /** 过期时间；与 effectiveTime 同时为空表示永久授权。 */
    @TableField("expire_time")
    private LocalDateTime expireTime;

    /** 审批状态：0-待审批，1-审批中，2-已批准，3-已拒绝。 */
    private Integer approvalStatus;

    /** 审批人 ID。 */
    private UUID approvedBy;

    /** 审批时间。 */
    private LocalDateTime approvedTime;

    /** 创建时间。 */
    @TableField(value = "create_time", fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    /** 创建人 ID。 */
    @TableField(value = "create_by", fill = FieldFill.INSERT)
    private UUID createBy;

    // ==================== 冗余字段（来�?db_user.sys_user�?===================

    /** 冗余字段：用户名。 */
    @TableField("username")
    private String username;

    /** 冗余字段：真实姓名。 */
    @TableField("real_name")
    private String realName;

    /** 冗余字段：用户状态。 */
    @TableField("user_status")
    private Integer userStatus;

    /**
     * 审批状态枚�?
     */
    @Getter
    public enum ApprovalStatus {
        PENDING(0, "Pending"),
        IN_PROGRESS(1, "In Progress"),
        APPROVED(2, "Approved"),
        REJECTED(3, "Rejected");

        /** 持久化的审批状态编码。 */
        private final int code;

        /** 审批状态显示名称。 */
        private final String desc;

        ApprovalStatus(int code, String desc) {
            this.code = code;
            this.desc = desc;
        }
    }

    /**
     * 判断是否为临时授�?
     */
    public boolean isTemporary() {
        return effectiveTime != null && expireTime != null;
    }

    /**
     * 判断是否在有效期�?
     */
    public boolean isEffective() {
        if (approvalStatus == null || approvalStatus != ApprovalStatus.APPROVED.getCode()) {
            return false;
        }
        if (!isTemporary()) {
            return true; // 永久授权
        }
        LocalDateTime now = LocalDateTime.now();
        return now.isAfter(effectiveTime) && now.isBefore(expireTime);
    }
}
