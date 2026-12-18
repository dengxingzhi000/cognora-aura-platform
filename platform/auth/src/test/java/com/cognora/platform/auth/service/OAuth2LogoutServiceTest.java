package com.cognora.platform.auth.service;

import com.cognora.platform.common.security.util.JwtUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.server.authorization.OAuth2Authorization;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationService;
import org.springframework.security.oauth2.server.authorization.OAuth2TokenType;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClient;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClientRepository;

import java.util.UUID;

import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 客户端定向登出只能撤销属于该 clientId 的授权。
 */
@ExtendWith(MockitoExtension.class)
class OAuth2LogoutServiceTest {

    private static final String TOKEN = "access-token";
    private static final String CLIENT_ID = "cognora-aura-web";

    @Mock private OAuth2AuthorizationService authorizationService;
    @Mock private RegisteredClientRepository registeredClientRepository;
    @Mock private JwtUtils jwtUtils;

    private OAuth2LogoutService service;
    private RegisteredClient client;
    private OAuth2Authorization authorization;
    private final UUID userId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new OAuth2LogoutService(authorizationService, registeredClientRepository, jwtUtils);
        client = RegisteredClient.withId("registered-client-id")
                .clientId(CLIENT_ID)
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .redirectUri("https://example.test/callback")
                .build();
        authorization = OAuth2Authorization.withRegisteredClient(client)
                .principalName("alice")
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .build();
    }

    @Test
    void revokesWhenAuthorizationBelongsToRequestedClient() {
        when(authorizationService.findByToken(TOKEN, OAuth2TokenType.ACCESS_TOKEN)).thenReturn(authorization);
        when(registeredClientRepository.findByClientId(CLIENT_ID)).thenReturn(client);

        service.revokeClientAuthorization(TOKEN, CLIENT_ID, userId);

        verify(authorizationService).remove(authorization);
    }

    @Test
    void skipsWhenAuthorizationBelongsToAnotherClient() {
        when(authorizationService.findByToken(TOKEN, OAuth2TokenType.ACCESS_TOKEN)).thenReturn(authorization);
        RegisteredClient other = RegisteredClient.withId("other-registered-id")
                .clientId("cognora-aura-mall")
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .redirectUri("https://example.test/callback")
                .build();
        when(registeredClientRepository.findByClientId("cognora-aura-mall")).thenReturn(other);

        service.revokeClientAuthorization(TOKEN, "cognora-aura-mall", userId);

        verify(authorizationService, never()).remove(authorization);
    }

    @Test
    void skipsUnknownClient() {
        when(authorizationService.findByToken(TOKEN, OAuth2TokenType.ACCESS_TOKEN)).thenReturn(authorization);
        when(registeredClientRepository.findByClientId("rogue-client")).thenReturn(null);

        service.revokeClientAuthorization(TOKEN, "rogue-client", userId);

        verify(authorizationService, never()).remove(authorization);
    }

    @Test
    void skipsWhenAuthorizationNotFound() {
        when(authorizationService.findByToken(TOKEN, OAuth2TokenType.ACCESS_TOKEN)).thenReturn(null);

        service.revokeClientAuthorization(TOKEN, CLIENT_ID, userId);

        verify(authorizationService, never()).remove(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void globalLogoutRevokesAllUserTokens() {
        service.revokeAllTokens(userId);

        verify(jwtUtils).revokeAllUserTokens(userId);
    }
}
