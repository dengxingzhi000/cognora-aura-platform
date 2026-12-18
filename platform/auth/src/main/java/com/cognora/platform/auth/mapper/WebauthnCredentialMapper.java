package com.cognora.platform.auth.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cognora.platform.auth.domain.entity.WebauthnCredential;
import org.apache.ibatis.annotations.*;

import java.util.List;
import java.util.UUID;

/**
 * WebAuthn 凭证 Mapper 接口。
 *
 * <p>提供对 WebAuthn 凭证数据的基本操作：</p>
 * <ul>
 *   <li>查询用户的有效凭证</li>
 *   <li>按凭证 ID 全局查询（credential_id 全局唯一，含已停用记录）</li>
 *   <li>更新凭证的签名计数与使用时间</li>
 *   <li>更新凭证关联的设备名称</li>
 *   <li>禁用或删除凭证</li>
 * </ul>
 *
 * <p>WebAuthn 是一种现代的身份验证标准，允许用户使用生物识别、安全密钥等进行无密码登录。</p>
 */
@Mapper
public interface WebauthnCredentialMapper extends BaseMapper<WebauthnCredential> {

    /**
     * 按全局唯一的凭证 ID 查询单个凭证（不过滤启用状态）。
     *
     * <p>用于注册判重：数据库对 {@code credential_id} 有全局唯一约束，
     * 已停用的同 ID 凭证同样不能被再次注册。</p>
     *
     * @param credentialId 凭证 ID，不能为空
     * @return 匹配的凭证，不存在时返回 null
     */
    @Select("""
            SELECT * FROM webauthn_credential
            WHERE credential_id = #{credentialId}
            LIMIT 1
            """)
    WebauthnCredential findByCredentialId(@Param("credentialId") String credentialId);

    /**
     * 根据用户 ID 和凭证 ID 查询单个有效凭证。
     *
     * @param userId 用户 ID，不能为空
     * @param credentialId 凭证 ID，不能为空
     * @return 匹配的启用凭证，不存在时返回 null
     */
    @Select("""
            SELECT * FROM webauthn_credential
            WHERE user_id = #{userId} AND credential_id = #{credentialId} AND is_active = TRUE
            LIMIT 1
            """)
    WebauthnCredential findByUserIdAndCredId(@Param("userId") UUID userId,
                                             @Param("credentialId") String credentialId);

    /**
     * 更新签名计数器和最后使用时间。
     *
     * <p>每次成功使用凭证进行身份验证后调用，自定义 SQL 不走 MyBatis-Plus 自动填充，
     * 因此显式维护 {@code updated_time}。</p>
     *
     * @param userId 用户 ID，不能为空
     * @param credentialId 凭证 ID，不能为空
     * @param signCount 新的签名计数
     */
    @Update("""
            UPDATE webauthn_credential
            SET sign_count = #{signCount}, last_used_at = NOW(), updated_time = NOW()
            WHERE user_id = #{userId} AND credential_id = #{credentialId}
            """)
    void updateSignCount(@Param("userId") UUID userId,
                         @Param("credentialId") String credentialId,
                         @Param("signCount") Long signCount);

    /**
     * 更新启用凭证的设备名称。
     *
     * @param userId 用户 ID，不能为空
     * @param credentialId 凭证 ID，不能为空
     * @param deviceName 新的设备名称，不能为空
     * @return 影响的行数，正常情况应为 1
     */
    @Update("""
            UPDATE webauthn_credential
            SET device_name = #{deviceName}, updated_time = NOW()
            WHERE user_id = #{userId} AND credential_id = #{credentialId} AND is_active = TRUE
            """)
    int updateDeviceName(@Param("userId") UUID userId,
                         @Param("credentialId") String credentialId,
                         @Param("deviceName") String deviceName);

    /**
     * 禁用凭证（软删除）。
     *
     * @param userId 用户 ID，不能为空
     * @param credentialId 凭证 ID，不能为空
     * @return 影响的行数，正常情况应为 1
     */
    @Update("""
            UPDATE webauthn_credential
            SET is_active = FALSE, updated_time = NOW()
            WHERE user_id = #{userId} AND credential_id = #{credentialId}
            """)
    int disableCredential(@Param("userId") UUID userId,
                          @Param("credentialId") String credentialId);

    /**
     * 删除凭证（硬删除）。
     *
     * <p>注意：这是一个不可逆的操作。</p>
     *
     * @param userId 用户 ID，不能为空
     * @param credentialId 凭证 ID，不能为空
     * @return 影响的行数，正常情况应为 1
     */
    @Delete("""
            DELETE FROM webauthn_credential
            WHERE user_id = #{userId} AND credential_id = #{credentialId}
            """)
    int deleteByUserIdAndCredId(@Param("userId") UUID userId,
                                @Param("credentialId") String credentialId);

    /**
     * 列出用户所有有效凭证，按最后使用时间倒序（未使用过的按创建时间倒序）。
     *
     * @param userId 用户 ID，不能为空
     * @return 用户的所有有效凭证列表，不存在时返回空列表
     */
    @Select("""
            SELECT * FROM webauthn_credential
            WHERE user_id = #{userId} AND is_active = TRUE
            ORDER BY last_used_at DESC NULLS LAST, created_time DESC
            """)
    List<WebauthnCredential> listActiveCredentials(@Param("userId") UUID userId);
}
