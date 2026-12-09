package com.cognora.platform.common.log.interceptor;

import java.util.UUID;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.cognora.platform.common.log.util.LogUtils;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

class LogInterceptorTest {

    private static final UUID USER_ID = UUID.fromString("019a0aee-0000-7000-8000-000000000003");

    private final ListAppender<ILoggingEvent> appender = new ListAppender<>();
    private final Logger logger = (Logger) LoggerFactory.getLogger(LogUtils.class);
    private final LogInterceptor interceptor = new LogInterceptor();

    @BeforeEach
    void setUp() {
        appender.start();
        logger.addAppender(appender);
        authenticate();
    }

    @AfterEach
    void tearDown() {
        logger.detachAppender(appender);
        appender.stop();
        SecurityContextHolder.clearContext();
        MDC.clear();
    }

    @Test
    void putsTheFullUserIdIntoTheLoggingContext() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/orders");
        MockHttpServletResponse response = new MockHttpServletResponse();

        interceptor.preHandle(request, response, new Object());

        assertEquals(USER_ID.toString(), MDC.get("userId"));
        assertEquals("operator", MDC.get("username"));
        assertNotNull(response.getHeader("X-Request-ID"));
    }

    @Test
    void keepsTheContextEmptyForAnonymousCalls() {
        SecurityContextHolder.clearContext();
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/orders");

        interceptor.preHandle(request, new MockHttpServletResponse(), new Object());

        assertNull(MDC.get("userId"));
    }

    @Test
    void logsTheApiCallAndClearsTheContextAfterwards() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/orders");
        MockHttpServletResponse response = new MockHttpServletResponse();
        response.setStatus(200);

        interceptor.preHandle(request, response, new Object());
        interceptor.afterCompletion(request, response, new Object(), null);

        assertNull(MDC.get("userId"));
        assertNull(MDC.get("requestId"));
        assertEquals(1, appender.list.size());
        assertEquals(true, appender.list.get(0).getFormattedMessage().contains("\"uri\":\"/api/v1/orders\""));
    }

    private void authenticate() {
        Jwt jwt = Jwt.withTokenValue("token").header("alg", "none")
                .claim("userId", USER_ID.toString())
                .claim("preferred_username", "operator")
                .build();
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                jwt, null, List.of(new SimpleGrantedAuthority("ROLE_OPERATOR"))));
    }
}
