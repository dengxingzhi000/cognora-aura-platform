package com.cognora.platform.system.domain.entity;

import com.baomidou.mybatisplus.annotation.*;

import java.time.LocalDateTime;
import java.util.UUID;

import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

/**
 * 部门表。
 *
 * @author author
 * @since 2025-11-07
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("sys_dept")
public class SysDept {

    /** 部门 ID。 */
    @TableId(value = "id", type = IdType.NONE)
    private UUID id;

    /** 所属租户 ID。 */
    @TableField(value = "tenant_id", fill = FieldFill.INSERT)
    private UUID tenantId;

    /** 上级部门 ID；顶级部门为 null。 */
    @TableField("parent_id")
    private UUID parentId;

    /** 部门编码。 */
    @TableField("dept_code")
    private String deptCode;

    /** 部门名称。 */
    @TableField("dept_name")
    private String deptName;

    /** 部门类型：1-业务部门，2-管理部门，3-支持部门。 */
    @TableField("dept_type")
    private Integer deptType;

    /** 部门层级，根部门为 1。 */
    @TableField("dept_level")
    private Integer deptLevel;

    /** 部门路径，形如 "总部 > 技术部"。 */
    @TableField("dept_path")
    private String deptPath;

    /** 部门负责人 ID（跨库关联 db_user.sys_user）。 */
    @TableField("leader_id")
    private UUID leaderId;

    /** 部门联系电话。 */
    @TableField("phone")
    private String phone;

    /** 部门邮箱。 */
    @TableField("email")
    private String email;

    /** 数据隔离级别：1-普通，2-加密，3-完全隔离。 */
    @TableField("isolation_level")
    private Integer isolationLevel;

    /** 同级排序号。 */
    @TableField("sort_order")
    private Integer sortOrder;

    /** 状态：0-禁用，1-启用。 */
    @TableField("status")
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
    @TableField("deleted")
    private Boolean deleted;

    // ==================== 冗余字段（来自db_user.sys_user？===================

    /** 冗余字段：负责人姓名。 */
    @TableField("leader_name")
    private String leaderName;

    /** 冗余字段：负责人电话。 */
    @TableField("leader_phone")
    private String leaderPhone;
}
