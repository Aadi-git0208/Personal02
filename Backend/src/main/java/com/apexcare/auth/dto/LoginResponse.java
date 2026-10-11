/*
 * Decompiled with CFR 0.152.
 */
package com.apexcare.auth.dto;

import com.apexcare.auth.dto.UserResponse;

public class LoginResponse {
    private String token;
    private String type;
    private UserResponse user;

    public LoginResponse() {
    }

    public LoginResponse(String token, String type, UserResponse user) {
        this.token = token;
        this.type = type;
        this.user = user;
    }

    public String getToken() {
        return this.token;
    }

    public String getType() {
        return this.type;
    }

    public UserResponse getUser() {
        return this.user;
    }
}

