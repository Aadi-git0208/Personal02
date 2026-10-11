/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  com.fasterxml.jackson.annotation.JsonCreator
 *  com.fasterxml.jackson.annotation.JsonValue
 */
package com.apexcare.auth.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

public enum Role {
    PATIENT,
    DOCTOR,
    ADMIN;


    @JsonValue
    public String toValue() {
        return this.name().toLowerCase();
    }

    @JsonCreator
    public static Role fromValue(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        for (Role role : Role.values()) {
            if (!role.name().equalsIgnoreCase(value.trim())) continue;
            return role;
        }
        throw new IllegalArgumentException("Invalid role: " + value);
    }

    public String authority() {
        return "ROLE_" + this.name();
    }
}

