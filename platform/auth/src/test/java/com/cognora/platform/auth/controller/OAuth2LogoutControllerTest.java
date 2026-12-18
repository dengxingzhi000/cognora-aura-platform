package com.cognora.platform.auth.controller;

import com.cognora.platform.auth.service.OAuth2LogoutService;
import com.cognora.platform.common.exception.UnauthorizedException;
import com.cognora.platform.common.security.util.JwtUtils;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * OAuth2 登出控制器：Authorization 头解析必须安全且大小写不敏感。
 */
@ExtendWith(MockitoExtension.class)
class OAuth2LogoutControllerTest {

    @Mock private OAuth2LogoutService logoutService;
    @Mock private JwtUtils jwtUtils;
    @InjectMocks private OAuth2LogoutController controller;

    @Test
    void rejectsMalformedAuthorizationHeader() {
        assertThrows(UnauthorizedException.class, () -> controller.logout("Basic abc", null));
        verifyNoInteractions(jwtUtils, logoutService);
    }

    @Test
    void rejectsShortHeaderWithoutSubstringFailure() {
        assertThrows(UnauthorizedException.class, () -> controller.logout("Bear", null));
        verifyNoInteractions(jwtUtils, logoutService);
    }

    @Test
    void acceptsCaseInsensitiveBearerPrefixAndTrimsToken() {
        UUID userId = UUID.randomUUID();
        when(jwtUtils.getUserIdFromToken("access-token")).thenReturn(userId);

        controller.logout("bearer   access-token ", null);

        verify(logoutService).revokeAllTokens(userId);
    }

    @Test
    void delegatesClientScopedLogoutWhenClientIdPresent() {
        UUID userId = UUID.randomUUID();
        when(jwtUtils.getUserIdFromToken("access-token")).thenReturn(userId);

        controller.logout("Bearer access-token", "cognora-aura-web");

        verify(logoutService).revokeClientAuthorization("access-token", "cognora-aura-web", userId);
    }
}
