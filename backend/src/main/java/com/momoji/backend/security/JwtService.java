package com.momoji.backend.security;

import com.momoji.backend.config.AppProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.Date;

@Service
public class JwtService {

    private final SecretKey secretKey;
    private final Duration expiresIn;

    public JwtService(AppProperties appProperties) {
        byte[] keyBytes = appProperties.getJwt().getSecret().getBytes(StandardCharsets.UTF_8);
        if (keyBytes.length < 32) {
            keyBytes = Arrays.copyOf(keyBytes, 32);
        }
        this.secretKey = Keys.hmacShaKeyFor(keyBytes);
        this.expiresIn = parseDuration(appProperties.getJwt().getExpiresIn());
    }

    public String generateToken(String id, String email, String role) {
        Instant now = Instant.now();
        return Jwts.builder()
                .claim("id", id)
                .claim("email", email)
                .claim("role", role)
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(expiresIn)))
                .signWith(secretKey)
                .compact();
    }

    public AdminPrincipal verifyToken(String token) {
        Claims claims = Jwts.parser()
                .verifyWith(secretKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();

        String id = claims.get("id", String.class);
        String email = claims.get("email", String.class);
        String role = claims.get("role", String.class);
        return new AdminPrincipal(id, email, role);
    }

    public Duration getExpiresIn() {
        return expiresIn;
    }

    static Duration parseDuration(String spec) {
        if (spec == null || spec.isBlank()) {
            return Duration.ofHours(8);
        }
        String trimmed = spec.trim().toLowerCase();
        try {
            if (trimmed.endsWith("ms")) {
                return Duration.ofMillis(Long.parseLong(trimmed.substring(0, trimmed.length() - 2)));
            }
            if (trimmed.endsWith("s")) {
                return Duration.ofSeconds(Long.parseLong(trimmed.substring(0, trimmed.length() - 1)));
            }
            if (trimmed.endsWith("m")) {
                return Duration.ofMinutes(Long.parseLong(trimmed.substring(0, trimmed.length() - 1)));
            }
            if (trimmed.endsWith("h")) {
                return Duration.ofHours(Long.parseLong(trimmed.substring(0, trimmed.length() - 1)));
            }
            if (trimmed.endsWith("d")) {
                return Duration.ofDays(Long.parseLong(trimmed.substring(0, trimmed.length() - 1)));
            }
            return Duration.ofMillis(Long.parseLong(trimmed));
        } catch (NumberFormatException ex) {
            return Duration.ofHours(8);
        }
    }
}
