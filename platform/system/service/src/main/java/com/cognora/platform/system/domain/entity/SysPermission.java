package com.cognora.platform.system.domain.entity;

import com.baomidou.mybatisplus.annotation.*;

import java.time.LocalDateTime;
import java.util.UUID;

import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

/**
 * 权限表。
 *
 * @author author
 * @since 2025-10-14
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("sys_permission")
public class SysPermission {

    /** 权限 ID。 */
    @TableId(value = "id", type = IdType.NONE)
    private UUID id;

    /** 所属租户 ID；平台级权限为 null。 */
    @TableField(value = "tenant_id", fill = FieldFill.INSERT)
    private UUID tenantId;

    /** 上级权限 ID；顶级权限为 null。 */
    private UUID parentId;

    /** 权限编码。 */
    private String permissionCode;

    /** 权限名称。 */
    private String permissionName;

    /** 权限类型：1-目录，2-菜单，3-按钮，4-API，5-数据。 */
    private Integer permissionType;

    /** 权限归属：PLATFORM-平台级，TENANT-租户级。 */
    @TableField("permission_scope")
    private String permissionScope;

    /** 前端路由路径。 */
    private String routePath;

    /** 前端组件路径。 */
    private String component;

    /** 前端重定向路径。 */
    private String redirect;

    /** 菜单图标。 */
    private String icon;

    /** API 路径，支持 Ant 风格通配符。 */
    private String apiPath;

    /** HTTP 方法；* 表示所有方法。 */
    @TableField("http_method")
    private String httpMethod;

    /** 权限等级：1-普通，2-敏感，3-机密，4-绝密。 */
    private Integer permissionLevel;

    /** 风险等级：1-低，2-中，3-高，4-极高。 */
    private Integer riskLevel;

    /** 是否需要审批。 */
    private Boolean needApproval;

    /** 是否需要双因子认证。 */
    private Boolean needTwoFactor;

    /** 同级排序号。 */
    private Integer sortOrder;

    /** 是否在菜单中显示。 */
    private Boolean visible;

    /** 状态：0-禁用，1-启用。 */
    private Integer status;

    /** 创建时间。 */
    @TableField(value = "create_time", fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    /** 创建人 ID。 */
    @TableField(value = "create_by", fill = FieldFill.INSERT)
    private UUID createBy;

    /** 更新时间。 */
    @TableField(value = "update_time", fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;

    /** 更新人 ID。 */
    @TableField(value = "update_by", fill = FieldFill.INSERT_UPDATE)
    private UUID updateBy;

    /** 逻辑删除标记：false-未删除，true-已删除。 */
    @TableLogic(value = "false", delval = "true")
    private Boolean deleted;
}
