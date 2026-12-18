package com.cognora.platform.auth.service;

import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.server.authorization.OAuth2Authorization;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClient;

import java.util.Set;

/**
 * 自定义授权服务接口。
 *
 * @author Deng
 * createData 2025/11/13 10:46
 * @version 1.0
 */
public interface ICustomAuthorizationService {

    /**
     * 创建 OAuth2 授权。
     *
     * @param client 已注册的客户端
     * @param principal 认证主体
     * @param authorizedScopes 已授权的作业域集合
     * @return OAuth2 授权对象
     */
    OAuth2Authorization createAuthorization(RegisteredClient client,
                                            Authentication principal,
                                            Set<String> authorizedScopes);
}
