package com.cognora.platform.system.domain.entity;

import java.math.BigDecimal;

import com.baomidou.mybatisplus.annotation.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

/**
 * 角色表。
 *
 * @author author
 * @since 2025-10-15
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("sys_role")
public class SysRole {

    /** 角色 ID。 */
    @TableId(value = "id", type = IdType.NONE)
    private UUID id;

    /** 所属租户 ID；平台角色为 null。 */
    @TableField(value = "tenant_id", fill = FieldFill.INSERT)
    private UUID tenantId;

    /** 角色编码。 */
    private String roleCode;

    /** 角色名称。 */
    private String roleName;

    /** 角色描述。 */
    private String roleDesc;

    /** 角色层级。 */
    @TableField("role_level")
    private Integer roleLevel;

    /** 数据权限范围：1-全部，2-自定义，3-本部门，4-本部门及以下，5-仅本人。 */
    private Integer dataScope;

    /** 最大审批金额。 */
    private BigDecimal maxApprovalAmount;

    /** 业务范围（JSONB 格式）。 */
    @TableField(typeHandler = JacksonTypeHandler.class)
    private Map<String, Object> businessScope;

    /** 角色类型：PLATFORM_ROLE-平台角色（跨租户），TENANT_ROLE-租户角色（租户内）。 */
    @TableField("role_type")
    private String roleType;

    /** 角色分类：BUSINESS-业务角色，FUNCTIONAL-职能角色，CUSTOM-自定义角色。 */
    @TableField("role_category")
    private String roleCategory;

    /** 自定义数据权限部门 ID 列表（dataScope=2 时使用）。 */
    @TableField(value = "custom_dept_ids", typeHandler = JacksonTypeHandler.class)
    private List<UUID> customDeptIds;

    /** 状态：0-禁用，1-启用。 */
    private Integer status;

    /** 同级排序号。 */
    private Integer sortOrder;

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
