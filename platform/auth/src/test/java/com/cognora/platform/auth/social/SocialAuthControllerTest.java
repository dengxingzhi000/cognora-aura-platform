package com.cognora.platform.auth.social;

import com.cognora.platform.common.security.util.HttpServletRequestUtils;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.net.URI;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class SocialAuthControllerTest {
    @Test
    void googleGetCallbackReachesTheSocialLoginService() throws Exception {
        SocialLoginService login = mock(SocialLoginService.class);
        SocialAuthController controller = new SocialAuthController(login, mock(HttpServletRequestUtils.class));
        MockMvc mvc = MockMvcBuilders.standaloneSetup(controller).build();
        URI destination = URI.create("https://console.example/zh-CN/auth/callback?ticket=ticket");
        when(login.callback("google", "browser", "state", "code", null, null, "203.0.113.7"))
                .thenReturn(destination);

        mvc.perform(get("/api/auth/oauth2/google/callback")
                        .header("X-Forwarded-For", "203.0.113.7")
                        .cookie(new Cookie("__Host-cognora-social", "browser"))
                        .queryParam("state", "state")
                        .queryParam("code", "code"))
                .andExpect(status().isFound())
                .andExpect(header().string("Location", destination.toString()));

        verify(login).callback("google", "browser", "state", "code", null, null, "203.0.113.7");
    }
}
