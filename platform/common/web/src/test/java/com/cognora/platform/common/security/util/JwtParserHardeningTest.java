package com.cognora.platform.common.security.util;

import com.cognora.platform.common.exception.UnauthorizedException;
import com.cognora.platform.common.security.properties.JwtProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.UnsupportedJwtException;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Regression tests for CVE-2026-142242 (JJWT <= 0.13.0 unbounded JWE payload decompression).
 *
 * <p>JJWT's default parser decrypts and decompresses compressed JWEs before
 * {@code parseSignedClaims} rejects them as non-JWS tokens. The parser built by
 * {@link JwtUtils#createParser()} must disable decompression and JWE decryption so
 * that neither a compressed JWE nor a compressed JWS is ever inflated.
 */
@DisplayName("JWT parser hardening (CVE-2026-142242)")
class JwtParserHardeningTest {

    private static final String SECRET = "dGhpc19pc19hX3Zlcnlfc2VjdXJlX3NlY3JldF9rZXlfdGhhdF9pc19hdF9sZWFzdF81MTJfYml0c19sb25nX2Zvcl9obWFjX3NoYTUxMl90b19mdW5jdGlvbl9wcm9wZXJseQ==";

    private JwtUtils jwtUtils;
    private SecretKey signingKey;

    @BeforeEach
    void setUp() {
        JwtProperties properties = mock(JwtProperties.class);
        when(properties.getSecret()).thenReturn(SECRET);
        jwtUtils = new JwtUtils(properties, null, null);
        jwtUtils.init();
        signingKey = Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    @DisplayName("Uncompressed HS512 JWS tokens still parse")
    void normalHs512JwsStillParses() {
        String token = Jwts.builder()
                .subject("user-1")
                .claim("username", "alice")
                .signWith(signingKey, Jwts.SIG.HS512)
                .compact();

        Claims claims = jwtUtils.createParser().parseSignedClaims(token).getPayload();
        assertThat(claims.getSubject()).isEqualTo("user-1");
        assertThat(jwtUtils.getUsernameFromToken(token)).isEqualTo("alice");
    }

    @ParameterizedTest
    @ValueSource(strings = {"DEF", "GZIP"})
    @DisplayName("Signed JWT with zip header is rejected before decompression")
    void compressedJwsIsRejected(String zip) {
        String token = Jwts.builder()
                .header().add("zip", zip).and()
                .subject("user-1")
                .signWith(signingKey, Jwts.SIG.HS512)
                .compact();

        assertThatThrownBy(() -> jwtUtils.createParser().parseSignedClaims(token))
                .isInstanceOf(UnsupportedJwtException.class)
                .hasMessageContaining("decompression is disabled");
        assertThatThrownBy(() -> jwtUtils.getUsernameFromToken(token))
                .isInstanceOf(UnauthorizedException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"DEF", "GZIP"})
    @DisplayName("Compressed JWE is rejected before decryption or decompression")
    void compressedJweIsRejected(String zip) {
        String header = Base64.getUrlEncoder().withoutPadding().encodeToString(
                ("{\"alg\":\"RSA-OAEP\",\"enc\":\"A256GCM\",\"zip\":\"" + zip + "\"}")
                        .getBytes(StandardCharsets.UTF_8));
        // A tiny compressed ciphertext that would inflate massively if decompression ran.
        String compressedCiphertext = Base64.getUrlEncoder().withoutPadding().encodeToString(
                new byte[32]);
        String jwe = String.join(".", header, compressedCiphertext, compressedCiphertext,
                compressedCiphertext, compressedCiphertext);

        assertThat(jwe.split("\\.")).hasSize(5);
        assertThatThrownBy(() -> jwtUtils.createParser().parseSignedClaims(jwe))
                .isInstanceOf(UnsupportedJwtException.class)
                .hasMessageContaining("decryption is disabled");
        assertThatThrownBy(() -> jwtUtils.revokeToken(jwe, "CVE-2026-142242"))
                .isInstanceOf(UnauthorizedException.class)
                .hasMessageContaining("Invalid token");
        assertThatThrownBy(() -> jwtUtils.getUsernameFromToken(jwe))
                .isInstanceOf(UnauthorizedException.class);
    }
}
