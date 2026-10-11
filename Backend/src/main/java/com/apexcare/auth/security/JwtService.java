/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  io.jsonwebtoken.Claims
 *  io.jsonwebtoken.Jwts
 *  io.jsonwebtoken.security.Keys
 *  jakarta.annotation.PostConstruct
 *  org.springframework.beans.factory.annotation.Value
 *  org.springframework.stereotype.Service
 */
package com.apexcare.auth.security;

import com.apexcare.auth.model.User;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.annotation.PostConstruct;
import java.nio.charset.StandardCharsets;
import java.security.Key;
import java.util.Date;
import javax.crypto.SecretKey;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class JwtService {
    private final String secret;
    private final long expirationMs;
    private SecretKey signingKey;

    public JwtService(@Value(value="${app.jwt.secret}") String secret, @Value(value="${app.jwt.expiration-ms}") long expirationMs) {
        this.secret = secret;
        this.expirationMs = expirationMs;
    }

    @PostConstruct
    void validateSecret() {
        byte[] keyBytes = this.secret.getBytes(StandardCharsets.UTF_8);
        if (keyBytes.length < 32) {
            throw new IllegalStateException("JWT_SECRET must be at least 32 characters long");
        }
        this.signingKey = Keys.hmacShaKeyFor((byte[])keyBytes);
    }

    public String generateToken(User user) {
        Date issuedAt = new Date();
        Date expiration = new Date(issuedAt.getTime() + this.expirationMs);
        return Jwts.builder().subject(user.getEmail()).claim("userId", (Object)user.getId()).claim("role", (Object)user.getRole().toValue()).issuedAt(issuedAt).expiration(expiration).signWith((Key)this.signingKey).compact();
    }

    public String extractEmail(String token) {
        return this.parseClaims(token).getSubject();
    }

    public boolean isTokenValid(String token) {
        this.parseClaims(token);
        return true;
    }

    public Claims parseClaims(String token) {
        return (Claims)Jwts.parser().verifyWith(this.signingKey).build().parseSignedClaims((CharSequence)token).getPayload();
    }
}

