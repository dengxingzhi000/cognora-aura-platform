package com.cognora.platform.system.mapper;

import com.cognora.platform.system.domain.entity.SysUser;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;
import java.util.UUID;

@Mapper
public interface SocialAccountMapper {
    // The legacy user database has no tenant_id. Deployments with the column must match it.
    String TENANT = "(NOT jsonb_exists(to_jsonb(u), 'tenant_id') OR to_jsonb(u)->>'tenant_id' = CAST(#{tenantId} AS text))";
    String PROFILE = """
            jsonb_strip_nulls(jsonb_build_object('email', CAST(#{email} AS text),
                'name', CAST(#{name} AS text), 'picture', CAST(#{picture} AS text)))
            """;

    @Select("""
            SELECT u.id, u.username, u.status, u.locked_until
            FROM sys_user_oauth o JOIN sys_user u ON u.id = o.user_id
            WHERE o.provider = #{provider} AND o.oauth_openid = #{subject}
              AND NOT o.deleted AND NOT u.deleted AND
            """ + TENANT)
    SysUser findBoundUser(@Param("tenantId") UUID tenantId, @Param("provider") String provider,
                          @Param("subject") String subject);

    @Select("""
            SELECT u.id, u.username, u.status, u.locked_until
            FROM sys_user u WHERE lower(u.email) = #{email} AND NOT u.deleted AND
            """ + TENANT + " ORDER BY u.id LIMIT 2 FOR UPDATE")
    List<SysUser> lockByEmail(@Param("tenantId") UUID tenantId, @Param("email") String email);

    @Select("SELECT 1 FROM pg_advisory_xact_lock(hashtextextended(#{email}, 0))")
    int serializeByEmail(@Param("email") String email);

    @Insert("""
            INSERT INTO sys_user(id, username, password, email, real_name, avatar)
            VALUES(#{id}, #{username}, #{password}, #{email}, #{name}, #{picture})
            ON CONFLICT (username) DO NOTHING
            """)
    int provision(@Param("id") UUID id, @Param("username") String username, @Param("password") String password,
                  @Param("email") String email, @Param("name") String name, @Param("picture") String picture);

    @Select("""
            SELECT EXISTS (SELECT 1 FROM pg_attribute
                WHERE attrelid = 'sys_user'::regclass AND attname = 'tenant_id' AND NOT attisdropped)
            """)
    boolean hasTenantColumn();

    @Insert("""
            INSERT INTO sys_user(id, username, password, email, real_name, avatar, tenant_id)
            VALUES(#{id}, #{username}, #{password}, #{email}, #{name}, #{picture}, #{tenantId})
            ON CONFLICT (username) DO NOTHING
            """)
    int provisionForTenant(@Param("id") UUID id, @Param("username") String username, @Param("password") String password,
                           @Param("email") String email, @Param("name") String name, @Param("picture") String picture,
                           @Param("tenantId") UUID tenantId);

    @Insert("""
            INSERT INTO sys_user_oauth(user_id, provider, oauth_openid, oauth_email, oauth_nickname, oauth_avatar,
                                       raw_user_info, last_login_time)
            VALUES(#{userId}, #{provider}, #{subject}, #{email}, #{name}, #{picture},
            """ + PROFILE + """
            , now())
            ON CONFLICT (provider, oauth_openid) DO NOTHING
            """)
    int bind(@Param("userId") UUID userId, @Param("provider") String provider, @Param("subject") String subject,
             @Param("email") String email, @Param("name") String name, @Param("picture") String picture);

    @Update("""
            UPDATE sys_user_oauth
            SET oauth_email = COALESCE(#{email}, oauth_email),
                oauth_nickname = COALESCE(#{name}, oauth_nickname),
                oauth_avatar = COALESCE(#{picture}, oauth_avatar),
                raw_user_info = COALESCE(raw_user_info, '{}'::jsonb) ||
            """ + PROFILE + """
                ,
                last_login_time = now(), update_time = now()
            WHERE user_id = #{userId} AND provider = #{provider} AND oauth_openid = #{subject} AND NOT deleted
            """)
    int updateProfile(@Param("userId") UUID userId, @Param("provider") String provider,
                      @Param("subject") String subject, @Param("email") String email,
                      @Param("name") String name, @Param("picture") String picture);
}
