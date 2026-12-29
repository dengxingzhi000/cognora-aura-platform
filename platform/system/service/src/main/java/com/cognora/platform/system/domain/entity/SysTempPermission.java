package com.cognora.platform.system.domain.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * 临时权限表- 用于临时授权
 *
 * @author Deng
 * @since 2025-12-17
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("sys_temp_permission")
public class SysTempPermission {

    /** 临时权限 ID。 */
    @TableId(value = "id", type = IdType.ASSIGN_UUID)
    private UUID id;

    /** 用户 ID（跨库关联 db_user.sys_user）。 */
    @TableField("user_id")
    private UUID userId;

    /** 权限 ID（外键关联 sys_permission）。 */
    @TableField("permission_id")
    private UUID permissionId;

    /** 审批 ID（跨库关联 db_approval.sys_permission_approval）。 */
    @TableField("approval_id")
    private UUID approvalId;

    /** 生效时间。 */
    @TableField("effective_time")
    private LocalDateTime effectiveTime;

    /** 过期时间。 */
    @TableField("expire_time")
    private LocalDateTime expireTime;

    /** 状态：0-禁用，1-启用。 */
    @TableField("status")
    private Integer status;

    /** 创建时间。 */
    @TableField(value = "create_time", fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    /** 创建人 ID。 */
    @TableField(value = "create_by", fill = FieldFill.INSERT)
    private UUID createBy;

    /**
     * 判断是否在有效期内
     */
    public boolean isEffective() {
        if (status == null || status != 1) {
            return false;
        }
        LocalDateTime now = LocalDateTime.now();
        return now.isAfter(effectiveTime) && now.isBefore(expireTime);
    }
}