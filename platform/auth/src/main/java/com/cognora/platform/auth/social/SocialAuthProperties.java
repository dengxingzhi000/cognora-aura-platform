package com.cognora.platform.auth.social;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.StringUtils;

import java.net.URI;
import java.util.UUID;

@ConfigurationProperties("cognora.auth.social")
public record SocialAuthProperties(boolean enabled, UUID tenantId, URI frontendBaseUrl,
                                   boolean autoProvision, Client google, Client apple) {
    public boolean available() {
        return enabled && tenantId != null && isHttps(frontendBaseUrl);
    }

    private static boolean isHttps(URI uri) {
        return uri != null && "https".equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null
                && uri.getUserInfo() == null && uri.getQuery() == null && uri.getFragment() == null;
    }

    public record Client(String clientId, String clientSecret, URI redirectUri) {
        boolean configured() {
            return StringUtils.hasText(clientId) && StringUtils.hasText(clientSecret) && isHttps(redirectUri);
        }

        @Override
        public String toString() {
            return "Social OAuth client";
        }
    }
}
