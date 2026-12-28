package com.cognora.platform.common.security.config;

import com.cognora.platform.common.security.filter.JwtAuthenticationFilter;
import com.cognora.platform.common.constant.HttpHeaderConstants;
import com.cognora.platform.common.security.audience.TokenAudienceFilter;
import com.cognora.platform.common.security.filter.SqlInjectionFilter;
import com.cognora.platform.common.security.handler.JwtAccessDeniedHandler;
import com.cognora.platform.common.security.handler.JwtAuthenticationEntryPoint;
import com.cognora.platform.common.security.stepup.StepUpFilter;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.annotation.web.configurers.HeadersConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.config.Customizer;
import org.springframework.util.StringUtils;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.authentication.logout.LogoutFilter;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.Arrays;
import java.util.List;

/**
 * SpringSecurity 閰嶇疆锟?
 *
 * @author Deng
 * createData 2025/10/11 10:37
 * @version 1.0
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity(securedEnabled = true, jsr250Enabled = true)
@RequiredArgsConstructor
public class SecurityConfig {
    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final SqlInjectionFilter sqlInjectionFilter;
    private final JwtAuthenticationEntryPoint jwtAuthenticationEntryPoint;
    private final JwtAccessDeniedHandler jwtAccessDeniedHandler;
    @Autowired(required = false)
    private TokenAudienceFilter tokenAudienceFilter;
    @Autowired(required = false)
    private StepUpFilter stepUpFilter;
    private final SecurityHeadersProperties securityHeadersProperties;

    /**
     * Spring Security 涓昏繃婊ゅ櫒锟?
     */
    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http, AuthenticationManager authenticationManager)
            throws Exception {
        http
                // 1锔忊儯 绂佺敤 CSRF锛堜娇锟絁WT锟?
                .csrf(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)

                // 2锔忊儯 CORS 閰嶇疆
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))

                // 3锔忊儯 鏃犵姸锟絊ession 绠$悊
                .sessionManagement(session -> session
                        .sessionCreationPolicy(SessionCreationPolicy.STATELESS))

                // 4锔忊儯 寮傚父澶勭悊锛堣璇佷笌鎺堟潈锟?
                .exceptionHandling(exception -> exception
                        .authenticationEntryPoint(jwtAuthenticationEntryPoint)
                        .accessDeniedHandler(jwtAccessDeniedHandler))

                // 5锔忊儯 瀹夊叏澶撮厤锟?
                // 瀹夊叏澶撮厤锟?
                .headers(headers -> {
                    if (!securityHeadersProperties.isEnabled()) {
                        return;
                    }
                    if (securityHeadersProperties.isHstsEnabled()) {
                        headers.httpStrictTransportSecurity(hsts -> hsts
                                .includeSubDomains(securityHeadersProperties.isHstsIncludeSubdomains())
                                .maxAgeInSeconds(securityHeadersProperties.getHstsMaxAgeSeconds()));
                    } else {
                        headers.httpStrictTransportSecurity(HeadersConfigurer.HstsConfig::disable);
                    }

                    if (securityHeadersProperties.isFrameOptionsEnabled()) {
                        headers.frameOptions(HeadersConfigurer.FrameOptionsConfig::deny);
                    } else {
                        headers.frameOptions(HeadersConfigurer.FrameOptionsConfig::disable);
                    }

                    if (securityHeadersProperties.isContentTypeOptionsEnabled()) {
                        headers.contentTypeOptions(Customizer.withDefaults());
                    } else {
                        headers.contentTypeOptions(HeadersConfigurer.ContentTypeOptionsConfig::disable);
                    }

                    headers.xssProtection(HeadersConfigurer.XXssConfig::disable);

                    headers.contentSecurityPolicy(csp -> csp
                            .policyDirectives("default-src 'self'; " +
                                    "script-src 'self' https://cdn.jsdelivr.net; " +
                                    "style-src 'self' 'unsafe-inline'; " +
                                    "img-src 'self' data: https:; " +
                                    "frame-ancestors 'none'"));

                    if (securityHeadersProperties.isReferrerPolicyEnabled()) {
                        headers.referrerPolicy(referrer -> referrer.policy(
                                resolveReferrerPolicy(securityHeadersProperties.getReferrerPolicy())));
                    }
                })

                // 6锔忊儯 鎺堟潈瑙勫垯
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(
                                "/api/auth/login",
                                "/api/auth/register",
                                "/api/auth/refresh",
                                "/api/auth/oauth2/**",
                                "/api/auth/logout",
                                // Signed service-to-service audit write channel. Only scm-audit
                                // exposes this route; AuditWriteRequestGuard enforces the HMAC.
                                "/sys-audit-log",
                                // Signed "order is paid" write-back. Only ecom-order-center exposes
                                // this route; it is listed in
                                // ApiAccessControlProperties.internalSignaturePaths, and
                                // InternalEndpointSignatureFilter (ordered before this chain)
                                // rejects anything without a valid service signature. Without
                                // permitAll here the caller is a service with no user token, so
                                // Spring Security answered 401 before the signature was checked.
                                "/api/v1/orders/*/pay",
                                // Signed "live tip is paid" write-back from ecom-payment.
                                // Same pattern as the order-paid route: the caller is a service
                                // without a user token, and InternalEndpointSignatureFilter
                                // already rejects anything that does not carry the HMAC.
                                "/api/v1/live/tips/*/paid",
                                // Signed service-to-service internal route for writing live chat
                                // messages. It carries no user JWT: listed in
                                // ApiAccessControlProperties.internalSignaturePaths, and
                                // InternalEndpointSignatureFilter (ordered before this chain)
                                // rejects anything without a valid service HMAC. The buyer-facing
                                // ws-ticket route is deliberately NOT permitAll — it requires a
                                // user JWT.
                                "/api/v1/live/rooms/*/messages/internal",
                                // Signed service-to-service permission lookups. Access tokens no
                                // longer carry the permission list (a tenant administrator's token
                                // was ~26KB, past a browser's ~4KB per-cookie limit), so every
                                // service resolves permissions per request through these two
                                // routes. They are protected by the HMAC in
                                // ApiAccessControlProperties.internalSignaturePaths — the same
                                // channel /find-by-url already uses — so requiring a user
                                // authentication here made the lookup impossible: the caller is
                                // a service, not a logged-in user.
                                "/api/system/permissions/find-by-url",
                                "/api/system/permissions/user/**",
                                "/api/public/**",
                                // Error dispatches carry no authentication (the JWT filter skips
                                // ERROR dispatch), so denying /error rewrites every 5xx as a 401.
                                "/error"
                        ).permitAll()
                        .requestMatchers("/actuator/health", "/actuator/info").permitAll()
                        .anyRequest().authenticated())

                // 7锔忊儯 鎸囧畾璁よ瘉绠$悊鍣紙鏇夸唬 DaoAuthenticationProvider锟?
                .authenticationManager(authenticationManager)

                // 8锔忊儯 娣诲姞鑷畾涔夎繃婊ゅ櫒
                .addFilterBefore(sqlInjectionFilter, LogoutFilter.class)
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);

        if (stepUpFilter != null) {
            http.addFilterAfter(stepUpFilter, JwtAuthenticationFilter.class);
        }
        if (tokenAudienceFilter != null) {
            http.addFilterAfter(tokenAudienceFilter,
                    stepUpFilter != null ? StepUpFilter.class : JwtAuthenticationFilter.class);
        }

        return http.build();
    }

    /** Shared by every service that hashes or verifies passwords; not tied to the UAA beans. */
    @Bean
    @ConditionalOnMissingBean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration configuration) throws Exception {
        return configuration.getAuthenticationManager();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOriginPatterns(Arrays.asList(
                "https://*.bank.com",
                "https://*.nearsync.com",
                "http://localhost:*"
        ));
        configuration.setAllowedMethods(Arrays.asList("GET", "POST", "PUT", "DELETE", "OPTIONS", "PATCH"));
        configuration.setAllowedHeaders(Arrays.asList("Authorization", "Content-Type", HttpHeaderConstants.TENANT_ID, HttpHeaderConstants.REQUEST_ID, HttpHeaderConstants.TIMEZONE, HttpHeaderConstants.SIGNATURE_TIMESTAMP, HttpHeaderConstants.SIGNATURE_NONCE, HttpHeaderConstants.SIGNATURE, HttpHeaderConstants.SIGNATURE_APP_ID, HttpHeaderConstants.SIGNATURE_VERSION));
        configuration.setExposedHeaders(Arrays.asList(
                "Authorization",
                "X-Total-Count",
                HttpHeaderConstants.REQUEST_ID,
                "X-StepUp-Required"
        ));
        configuration.setAllowCredentials(true);
        configuration.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        CorsConfiguration appleCallback = new CorsConfiguration(configuration);
        appleCallback.addAllowedOriginPattern("https://appleid.apple.com");
        appleCallback.setAllowedMethods(List.of("POST"));
        source.registerCorsConfiguration("/api/auth/oauth2/apple/callback", appleCallback);
        source.registerCorsConfiguration("/**", configuration);

        return source;
    }

    private ReferrerPolicyHeaderWriter.ReferrerPolicy resolveReferrerPolicy(String configured) {
        ReferrerPolicyHeaderWriter.ReferrerPolicy defaultPolicy =
                ReferrerPolicyHeaderWriter.ReferrerPolicy.STRICT_ORIGIN_WHEN_CROSS_ORIGIN;
        if (!StringUtils.hasText(configured)) {
            return defaultPolicy;
        }
        String normalized = configured.trim().toUpperCase().replace('-', '_');
        try {
            return ReferrerPolicyHeaderWriter.ReferrerPolicy.valueOf(normalized);
        } catch (IllegalArgumentException ex) {
            return defaultPolicy;
        }
    }
}
