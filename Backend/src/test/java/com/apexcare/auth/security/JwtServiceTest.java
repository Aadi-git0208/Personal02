/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  com.apexcare.auth.model.Role
 *  com.apexcare.auth.model.User
 *  com.apexcare.auth.security.JwtService
 *  io.jsonwebtoken.Claims
 *  io.jsonwebtoken.ExpiredJwtException
 *  org.assertj.core.api.Assertions
 *  org.junit.jupiter.api.BeforeEach
 *  org.junit.jupiter.api.Test
 */
package com.apexcare.auth.security;

import com.apexcare.auth.model.Role;
import com.apexcare.auth.model.User;
import com.apexcare.auth.security.JwtService;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import java.util.Date;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class JwtServiceTest {
    private JwtService jwtService;

    JwtServiceTest() {
    }

    @BeforeEach
    void setUp() {
        this.jwtService = new JwtService("TestOnlySecretKeyThatIsLongEnoughForHS256Algorithms!!", 3600000L);
        this.jwtService.validateSecret();
    }

    @Test
    void generateTokenContainsExpectedClaims() {
        User user = new User();
        user.setId(Long.valueOf(42L));
        user.setEmail("rahul@gmail.com");
        user.setRole(Role.PATIENT);
        String token = this.jwtService.generateToken(user);
        Claims claims = this.jwtService.parseClaims(token);
        Assertions.assertThat((String)token).isNotBlank();
        Assertions.assertThat((String)claims.getSubject()).isEqualTo("rahul@gmail.com");
        Assertions.assertThat((long)((Number)claims.get((Object)"userId")).longValue()).isEqualTo(42L);
        Assertions.assertThat((String)((String)claims.get("role", String.class))).isEqualTo("patient");
        Assertions.assertThat((Date)claims.getIssuedAt()).isNotNull();
        Assertions.assertThat((Date)claims.getExpiration()).isAfter(claims.getIssuedAt());
    }

    @Test
    void expiredTokenIsRejected() throws InterruptedException {
        JwtService shortLivedService = new JwtService("TestOnlySecretKeyThatIsLongEnoughForHS256Algorithms!!", 1L);
        shortLivedService.validateSecret();
        User user = new User();
        user.setId(Long.valueOf(1L));
        user.setEmail("rahul@gmail.com");
        user.setRole(Role.PATIENT);
        String token = shortLivedService.generateToken(user);
        Thread.sleep(20L);
        Assertions.assertThatThrownBy(() -> shortLivedService.parseClaims(token)).isInstanceOf(ExpiredJwtException.class);
    }
}

