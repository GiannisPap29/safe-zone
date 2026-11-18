package com.ecommerce.productservice.integration;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

import com.nimbusds.jose.jwk.source.ImmutableSecret;

// Creates tokens shaped like user-service's (HS256, sub = userId, "email" and "role" claims)
final class TestTokens {

    static final String SECRET = "integration-test-secret-with-at-least-32-bytes";

    private TestTokens() {
    }

    static String token(String userId, String role) {
        return token(userId, role, Instant.now(), Duration.ofHours(1));
    }

    static String expiredToken(String userId, String role) {
        return token(userId, role, Instant.now().minus(Duration.ofHours(2)), Duration.ofHours(1));
    }

    private static String token(String userId, String role, Instant issuedAt, Duration lifetime) {
        SecretKey key = new SecretKeySpec(SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        NimbusJwtEncoder encoder = new NimbusJwtEncoder(new ImmutableSecret<>(key));
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .subject(userId)
                .claim("email", userId + "@example.com")
                .claim("role", role)
                .issuedAt(issuedAt)
                .expiresAt(issuedAt.plus(lifetime))
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        return encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }
}
