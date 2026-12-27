package com.cognora.platform.auth.social;

import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;

import java.net.URI;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SocialProviderTest {
    private static final SocialAuthProperties.Client CLIENT =
            new SocialAuthProperties.Client("client", "secret", URI.create("https://console.example/auth/callback"));

    @Test
    void authorizesAppleWithFormPostAndGoogleWithPkce() {
        assertThat(SocialProvider.APPLE.authorizationUri(CLIENT, "state", "nonce", "challenge").toString())
                .contains("response_mode=form_post", "nonce=nonce")
                .doesNotContain("secret", "code_challenge");
        assertThat(SocialProvider.GOOGLE.authorizationUri(CLIENT, "state", "nonce", "challenge").toString())
                .contains("code_challenge_method=S256", "code_challenge=challenge", "nonce=nonce")
                .doesNotContain("secret", "response_mode");
    }

    @Test
    void requiresMatchingIssuerAudienceAndNonce() {
        assertThatThrownBy(() -> SocialProvider.APPLE.profile(token("https://accounts.google.com",
                "client", "nonce", "p@example.com", "true"), "client", "nonce", null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> SocialProvider.APPLE.profile(token("https://appleid.apple.com",
                "another-client", "nonce", "p@example.com", "true"), "client", "nonce", null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> SocialProvider.APPLE.profile(token("https://appleid.apple.com",
                "client", "other", "p@example.com", "true"), "client", "nonce", null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void usesOnlyProviderVerifiedEmailForFirstBinding() {
        Jwt apple = token("https://appleid.apple.com", "client", "nonce", "relay@privaterelay.appleid.com", "true");
        assertThat(SocialProvider.APPLE.profile(apple, "client", "nonce", "Name").verifiedEmail())
                .isEqualTo("relay@privaterelay.appleid.com");
        Jwt google = token("https://accounts.google.com", "client", "nonce", "person@gmail.com", true);
        assertThat(SocialProvider.GOOGLE.profile(google, "client", "nonce", null).verifiedEmail())
                .isEqualTo("person@gmail.com");
        Jwt unverified = token("https://accounts.google.com", "client", "nonce", "person@gmail.com", false);
        assertThat(SocialProvider.GOOGLE.profile(unverified, "client", "nonce", null).verifiedEmail()).isNull();
        Jwt nonAuthoritative = token("https://accounts.google.com", "client", "nonce", "person@example.com", true);
        assertThat(SocialProvider.GOOGLE.profile(nonAuthoritative, "client", "nonce", null).verifiedEmail()).isNull();
    }

    private static Jwt token(String issuer, String audience, String nonce, String email, Object verified) {
        Instant now = Instant.now();
        return Jwt.withTokenValue("decoded-id-token").header("alg", "RS256")
                .issuer(issuer).subject("provider-sub").audience(List.of(audience))
                .issuedAt(now).expiresAt(now.plusSeconds(120))
                .claim("nonce", nonce).claim("email", email).claim("email_verified", verified).build();
    }
}
