/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  jakarta.validation.constraints.Email
 *  jakarta.validation.constraints.NotBlank
 *  jakarta.validation.constraints.NotNull
 *  jakarta.validation.constraints.Size
 */
package com.apexcare.auth.dto;

import com.apexcare.auth.dto.validation.PublicRole;
import com.apexcare.auth.model.Role;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public class RegisterRequest {
    @NotBlank(message="Name is required")
    @Size(min=2, max=100, message="Name must be between 2 and 100 characters")
    private @NotBlank(message="Name is required") @Size(min=2, max=100, message="Name must be between 2 and 100 characters") String name;
    @NotBlank(message="Email is required")
    @Email(message="Email must be a valid email address")
    @Size(max=255, message="Email must be at most 255 characters")
    private @NotBlank(message="Email is required") @Email(message="Email must be a valid email address") @Size(max=255, message="Email must be at most 255 characters") String email;
    @NotBlank(message="Password is required")
    @Size(min=6, max=72, message="Password must be between 6 and 72 characters")
    private @NotBlank(message="Password is required") @Size(min=6, max=72, message="Password must be between 6 and 72 characters") String password;
    @NotNull(message="Role is required")
    @PublicRole
    private @NotNull(message="Role is required") Role role;

    public String getName() {
        return this.name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getEmail() {
        return this.email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getPassword() {
        return this.password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public Role getRole() {
        return this.role;
    }

    public void setRole(Role role) {
        this.role = role;
    }
}

