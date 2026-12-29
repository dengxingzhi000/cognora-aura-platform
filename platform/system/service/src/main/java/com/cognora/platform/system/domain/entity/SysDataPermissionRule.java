package com.cognora.platform.system.domain.entity;

import com.baomidou.mybatisplus.annotation.*;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
import com.cognora.platform.common.mybatisPlus.handler.StringArrayTypeHandler;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.experimental.Accessors;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;

/**
 * 数据权限规则�?
 *
 * @author Deng
 * @since 2025-12-15
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName(value = "sys_data_permission_rule", autoResultMap = true)
public class SysDataPermissionRule {

    /** 规则 ID。 */
    @TableId(value = "id", type = IdType.ASSIGN_UUID)
    private UUID id;

    /** 所属租户 ID。 */
    @TableField(value = "tenant_id", fill = FieldFill.INSERT)
    private UUID tenantId;

    /** 规则名称。 */
    private String ruleName;

    /** 规则编码。 */
    private String ruleCode;

    /** 规则适用的资源类型。 */
    private String resourceType;

    /** 规则类型：1-全部，2-自定义 SQL，3-本部门，4-本部门及以下，5-仅本人。 */
    private Integer ruleType;

    /** 规则配置（JSONB 格式）。 */
    @TableField(typeHandler = JacksonTypeHandler.class)
    private Map<String, Object> ruleConfig;

    /** 自定义 SQL 过滤条件。 */
    private String sqlCondition;

    /** 可见字段列表。 */
    @TableField(typeHandler = StringArrayTypeHandler.class)
    private String[] visibleFields;

    /** 可编辑字段列表。 */
    @TableField(typeHandler = StringArrayTypeHandler.class)
    private String[] editableFields;

    /** 脱敏字段列表。 */
    @TableField(typeHandler = StringArrayTypeHandler.class)
    private String[] maskedFields;

    /** 规则优先级。 */
    private Integer priority;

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

    /**
     * 规则类型枚举
     */
    @Getter
    public enum RuleType {
        ALL(1, "All Data"),
        CUSTOM_SQL(2, "Custom SQL"),
        DEPT(3, "This Department"),
        DEPT_AND_CHILDREN(4, "Department and Below"),
        SELF(5, "Self Only");

        /** 持久化的规则类型编码。 */
        private final int code;

        /** 规则类型显示名称。 */
        private final String desc;

        RuleType(int code, String desc) {
            this.code = code;
            this.desc = desc;
        }
    }
}
