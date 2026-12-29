package com.cognora.platform.system.domain.entity;

import com.baomidou.mybatisplus.annotation.*;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.experimental.Accessors;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;

/**
 * OAuth 第三方登录绑定表
 *
 * @author Deng
 * @since 2025-12-15
 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName(value = "sys_user_oauth", autoResultMap = true)
public class SysUserOauth {

    /** 绑定 ID。 */
    @TableId(value = "id", type = IdType.ASSIGN_UUID)
    private UUID id;

    /** 用户 ID（外键关联 db_user.sys_user）。 */
    private UUID userId;

    /** OAuth 提供商：google、github、apple、wechat、dingtalk、feishu。 */
    private String provider;

    /** 第三方账号在该提供商下的唯一标识。 */
    @TableField("oauth_openid")
    private String oauthOpenid;

    /** 第三方账号的 unionId。 */
    private String oauthUnionId;

    /** 第三方账号邮箱。 */
    private String oauthEmail;

    /** 第三方账号昵称。 */
    private String oauthNickname;

    /** 第三方账号头像地址。 */
    private String oauthAvatar;

    /** 访问令牌。 */
    private String accessToken;

    /** 刷新令牌。 */
    private String refreshToken;

    /** 令牌过期时间。 */
    private LocalDateTime tokenExpireTime;

    /** 第三方返回的原始用户信息（JSONB 格式）。 */
    @TableField(typeHandler = JacksonTypeHandler.class)
    private Map<String, Object> rawUserInfo;

    /** 创建时间。 */
    @TableField(value = "create_time", fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    /** 更新时间。 */
    @TableField(value = "update_time", fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;

    /** 最近一次通过该第三方账号登录的时间。 */
    private LocalDateTime lastLoginTime;

    /** 逻辑删除标记：false-未删除，true-已删除。 */
    @TableLogic(value = "false", delval = "true")
    private Boolean deleted;

    /**
     * OAuth 提供商枚三
     */
    @Getter
    public enum Provider {
        GOOGLE("google"),
        GITHUB("github"),
        APPLE("apple"),
        WECHAT("wechat"),
        DINGTALK("dingtalk"),
        FEISHU("feishu");

        /** 持久化的提供商编码。 */
        private final String code;

        Provider(String code) {
            this.code = code;
        }
    }
}
