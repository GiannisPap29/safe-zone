package com.ecommerce.userservice.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.time.Duration;

import javax.crypto.SecretKey;

import org.junit.jupiter.api.Test;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jws;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import io.jsonwebtoken.security.SignatureException;
import io.jsonwebtoken.security.WeakKeyException;

class JwtServiceTest {

    private static final String SECRET = "test-secret-with-at-least-32-bytes-0123456789";

    private final JwtService jwtService = new JwtService(SECRET);

    @Test
    void tokenContainsUserIdEmailAndRole() {
        Claims claims = parse(jwtService.generateToken("u1", "alice@example.com", "SELLER"), SECRET).getPayload();

        assertThat(claims.getSubject()).isEqualTo("u1");
        assertThat(claims.get("email", String.class)).isEqualTo("alice@example.com");
        assertThat(claims.get("role", String.class)).isEqualTo("SELLER");
    }

    @Test
    void tokenIsSignedWithHs256AndExpiresAfter24Hours() {
        Jws<Claims> jws = parse(jwtService.generateToken("u1", "alice@example.com", "CLIENT"), SECRET);
        Claims claims = jws.getPayload();

        assertThat(jws.getHeader().getAlgorithm()).isEqualTo("HS256");
        long lifetime = claims.getExpiration().getTime() - claims.getIssuedAt().getTime();
        assertThat(Duration.ofMillis(lifetime)).isBetween(Duration.ofHours(24).minusSeconds(1),
                Duration.ofHours(24).plusSeconds(1));
    }

    @Test
    void tokenSignedWithAnotherSecretIsRejected() {
        String token = jwtService.generateToken("u1", "alice@example.com", "CLIENT");

        assertThatThrownBy(() -> parse(token, "another-secret-with-at-least-32-bytes-0123"))
                .isInstanceOf(SignatureException.class);
    }

    @Test
    void secretShorterThan32BytesIsRejected() {
        assertThatThrownBy(() -> new JwtService("too-short")).isInstanceOf(WeakKeyException.class);
    }

    private static Jws<Claims> parse(String token, String secret) {
        SecretKey key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        return Jwts.parser().verifyWith(key).build().parseSignedClaims(token);
    }
}
