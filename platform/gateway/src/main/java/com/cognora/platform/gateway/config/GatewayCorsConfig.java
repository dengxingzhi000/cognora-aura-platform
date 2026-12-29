package com.cognora.platform.gateway.config;

import com.cognora.platform.gateway.properties.GatewayCorsProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.reactive.CorsConfigurationSource;
import org.springframework.web.cors.reactive.UrlBasedCorsConfigurationSource;

import java.util.List;

/**
 * Reactive CORS source used by {@link GatewaySecurityConfig}.
 *
 * <p>The Spring Security filter chain owns CORS so the {@code OPTIONS} preflight
 * is answered before JWT authentication. Origins come from
 * {@code cognora.gateway.cors.allowed-origins}.
 */
@Configuration
@EnableConfigurationProperties(GatewayCorsProperties.class)
public class GatewayCorsConfig {

    private static final List<String> ALLOWED_METHODS =
            List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS", "HEAD");

    @Bean
    public CorsConfigurationSource corsConfigurationSource(GatewayCorsProperties properties) {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOriginPatterns(properties.getAllowedOrigins());
        configuration.setAllowedMethods(ALLOWED_METHODS);
        configuration.setAllowedHeaders(List.of("*"));
        configuration.setAllowCredentials(true);
        configuration.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        CorsConfiguration appleCallback = new CorsConfiguration(configuration);
        appleCallback.addAllowedOriginPattern("https://appleid.apple.com");
        appleCallback.setAllowedMethods(List.of("POST"));
        source.registerCorsConfiguration("/platform-auth/api/auth/oauth2/apple/callback", appleCallback);
        source.registerCorsConfiguration("/auth/api/auth/oauth2/apple/callback", appleCallback);
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }
}
