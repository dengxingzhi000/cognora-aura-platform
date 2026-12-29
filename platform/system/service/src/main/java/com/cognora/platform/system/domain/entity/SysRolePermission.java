package com.cognora.platform.system.domain.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * 角色权限关联表
 *
 * @author Deng
 * @since 2025-12-17
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("sys_role_permission")
public class SysRolePermission {

    /** 关联 ID。 */
    @TableId(value = "id", type = IdType.ASSIGN_UUID)
    private UUID id;

    /** 所属租户 ID。 */
    @TableField(value = "tenant_id", fill = FieldFill.INSERT)
    private UUID tenantId;

    /** 角色 ID（外键关联 sys_role）。 */
    @TableField("role_id")
    private UUID roleId;

    /** 权限 ID（外键关联 sys_permission）。 */
    @TableField("permission_id")
    private UUID permissionId;

    /** 创建时间。 */
    @TableField(value = "create_time", fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    /** 创建人 ID。 */
    @TableField(value = "create_by", fill = FieldFill.INSERT)
    private UUID createBy;
}