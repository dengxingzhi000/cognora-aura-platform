package com.cognora.platform.auth.social;

import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;
import tools.jackson.databind.JsonNode;

import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;

enum SocialProvider {
    GOOGLE("https://accounts.google.com/o/oauth2/v2/auth", "https://oauth2.googleapis.com/token",
            "https://www.googleapis.com/oauth2/v3/certs", "https://accounts.google.com", "openid email profile"),
    APPLE("https://appleid.apple.com/auth/authorize", "https://appleid.apple.com/auth/token",
            "https://appleid.apple.com/auth/keys", "https://appleid.apple.com", "name email");

    private final String authorizationEndpoint;
    private final String tokenEndpoint;
    final String jwksUri;
    private final String issuer;
    private final String scope;

    SocialProvider(String authorizationEndpoint, String tokenEndpoint, String jwksUri, String issuer, String scope) {
        this.authorizationEndpoint = authorizationEndpoint;
        this.tokenEndpoint = tokenEndpoint;
        this.jwksUri = jwksUri;
        this.issuer = issuer;
        this.scope = scope;
    }

    String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    SocialAuthProperties.Client client(SocialAuthProperties properties) {
        return this == GOOGLE ? properties.google() : properties.apple();
    }

    URI authorizationUri(SocialAuthProperties.Client client, String state, String nonce, String pkceChallenge) {
        UriComponentsBuilder uri = UriComponentsBuilder.fromUriString(authorizationEndpoint)
                .queryParam("client_id", "{client}")
                .queryParam("redirect_uri", "{redirect}")
                .queryParam("response_type", "code")
                .queryParam("scope", "{scope}")
                .queryParam("state", state)
                .queryParam("nonce", nonce);
        if (this == APPLE) {
            uri.queryParam("response_mode", "form_post");
        } else {
            uri.queryParam("code_challenge_method", "S256").queryParam("code_challenge", pkceChallenge);
        }
        return uri.encode().buildAndExpand(Map.of("client", client.clientId(),
                "redirect", client.redirectUri().toString(), "scope", scope)).toUri();
    }

    Profile exchange(RestClient http, JwtDecoder decoder, SocialAuthProperties.Client client,
                     String code, String nonce, String verifier, String appleName) {
        var form = new LinkedMultiValueMap<String, String>();
        form.add("grant_type", "authorization_code");
        form.add("client_id", client.clientId());
        form.add("client_secret", client.clientSecret());
        form.add("redirect_uri", client.redirectUri().toString());
        form.add("code", code);
        if (this == GOOGLE) {
            form.add("code_verifier", verifier);
        }
        JsonNode response = http.post().uri(tokenEndpoint).contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form).retrieve().body(JsonNode.class);
        JsonNode idTokenNode = response == null ? null : response.path("id_token");
        String idToken = (idTokenNode == null || idTokenNode.isMissingNode() || idTokenNode.isNull())
                ? null
                : idTokenNode.asString();
        if (!StringUtils.hasText(idToken)) {
            throw new IllegalArgumentException("Missing provider ID token");
        }
        return profile(decoder.decode(idToken), client.clientId(), nonce, appleName);
    }

    Profile profile(Jwt token, String clientId, String nonce, String appleName) {
        Map<String, Object> claims = token.getClaims();
        Object actualIssuer = claims.get("iss");
        boolean validIssuer = issuer.equals(String.valueOf(actualIssuer))
                || (this == GOOGLE && "accounts.google.com".equals(actualIssuer));
        List<String> audiences = token.getAudience();
        String subject = token.getSubject();
        String authorizedParty = token.getClaimAsString("azp");

        if (!validIssuer || audiences == null || !audiences.contains(clientId) || token.getExpiresAt() == null
                || token.getIssuedAt() == null || token.getIssuedAt().isAfter(Instant.now().plusSeconds(60))
                || !nonce.equals(token.getClaimAsString("nonce"))
                || !StringUtils.hasText(subject) || subject.length() > 255
                || ((audiences.size() > 1 || authorizedParty != null) && !clientId.equals(authorizedParty))) {
            throw new IllegalArgumentException("Invalid provider ID token claims");
        }

        String email = token.getClaimAsString("email");
        Object verified = claims.get("email_verified");
        boolean emailVerified = Boolean.TRUE.equals(verified) || (this == APPLE && "true".equals(verified));
        // Google cannot attest current ownership of a non-Gmail address without a Workspace domain.
        if (this == GOOGLE && email != null && !email.toLowerCase(Locale.ROOT).endsWith("@gmail.com")
                && !StringUtils.hasText(token.getClaimAsString("hd"))) {
            emailVerified = false;
        }
        return new Profile(subject, emailVerified ? email : null,
                this == APPLE ? appleName : token.getClaimAsString("name"),
                this == GOOGLE ? token.getClaimAsString("picture") : null);
    }

    record Profile(String subject, String verifiedEmail, String name, String picture) {}
}
