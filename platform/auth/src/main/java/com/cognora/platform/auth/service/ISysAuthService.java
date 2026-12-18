package com.cognora.platform.auth.service;

import com.cognora.platform.common.dto.user.LoginRequest;
import com.cognora.platform.common.dto.user.LoginResponse;
import com.cognora.platform.common.dto.user.UserInfo;
import com.cognora.platform.common.dto.user.UserSessionDTO;

import java.util.List;
import java.util.UUID;

/**
 * 系统认证服务接口。
 *
 * <p>提供核心的认证功能，包括用户登录、登出、令牌刷新等操作。</p>
 *
 * @author system
 * @since 2025-11-27
 */
public interface ISysAuthService {

    /**
     * 用户登录（兼容旧调用方，不记录设备信息）。
     *
     * @param request 登录请求参数，包含用户名和密码等信息
     * @param ipAddress 客户端 IP 地址
     * @param deviceId 设备 ID
     * @return 登录响应，包含访问令牌和刷新令牌
     */
    default LoginResponse login(LoginRequest request, String ipAddress, String deviceId) {
        return login(request, ipAddress, deviceId, null, null);
    }

    /**
     * 用户登录，并记录设备信息用于会话列表展示。
     *
     * @param request 登录请求参数，包含用户名和密码等信息
     * @param ipAddress 客户端 IP 地址
     * @param deviceId 设备 ID
     * @param userAgent 客户端 User-Agent，可为空
     * @param timezone  客户端 IANA 时区，可为空
     * @return 登录响应，包含访问令牌和刷新令牌
     */
    LoginResponse login(LoginRequest request, String ipAddress, String deviceId,
                        String userAgent, String timezone);

    /**
     * 用户登出。
     *
     * @param token 访问令牌
     * @param userId 用户 ID
     * @param reason 登出原因
     */
    void logout(String token, UUID userId, String reason);

    /**
     * 刷新访问令牌（兼容旧调用方，不更新设备信息）。
     *
     * @param refreshToken 刷新令牌
     * @param deviceId 设备 ID
     * @param ipAddress 客户端 IP 地址
     * @return 新的登录响应，包含新的访问令牌和刷新令牌
     */
    default LoginResponse refreshToken(String refreshToken, String deviceId, String ipAddress) {
        return refreshToken(refreshToken, deviceId, ipAddress, null, null);
    }

    /**
     * 刷新令牌，并沿用当前请求的设备信息更新会话。
     *
     * @param refreshToken 刷新令牌
     * @param deviceId 设备 ID
     * @param ipAddress 客户端 IP 地址
     * @param userAgent 客户端 User-Agent，可为空
     * @param timezone  客户端 IANA 时区，可为空
     * @return 新的登录响应，包含新的访问令牌和刷新令牌
     */
    LoginResponse refreshToken(String refreshToken, String deviceId, String ipAddress,
                               String userAgent, String timezone);

    /**
     * 强制用户登出。
     *
     * @param userId 用户 ID
     * @param reason 强制用户登出的原因
     */
    void forceLogout(UUID userId, String reason);

    /**
     * 获取用户信息。
     *
     * @param userId 用户 ID
     * @return 用户信息
     */
    UserInfo getUserInfo(UUID userId);

    /**
     * 列出当前访问令牌所属用户的全部有效会话。
     *
     * <p>用户身份只从传入的访问令牌解析，不接受调用方指定 userId。</p>
     *
     * @param accessToken 当前请求携带的访问令牌
     * @return 会话列表，当前令牌对应的会话标记为 current
     */
    List<UserSessionDTO> listSessions(String accessToken);

    /**
     * 撤销当前用户除当前设备外的全部访问令牌。
     *
     * <p>用户身份与保留设备均来自传入的访问令牌，不接受 userId 入参。</p>
     *
     * @param accessToken 当前请求携带的访问令牌
     * @return 实际撤销的会话数量
     */
    int logoutOtherSessions(String accessToken);

    /**
     * 管理员查看指定用户的全部有效会话。租户与数据范围校验由调用方 scm-system 完成。
     */
    List<UserSessionDTO> listUserSessions(UUID userId);

    /**
     * 管理员撤销指定用户的单个设备会话。
     *
     * @return 实际撤销数量（0 或 1）
     */
    int revokeUserSession(UUID userId, String deviceId, String reason);
}
