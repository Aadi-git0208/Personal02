/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  org.springframework.data.jpa.repository.JpaRepository
 */
package com.apexcare.auth.repository;

import com.apexcare.auth.model.Role;
import com.apexcare.auth.model.User;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserRepository
extends JpaRepository<User, Long> {
    public Optional<User> findByEmail(String var1);

    public boolean existsByEmail(String var1);

    public boolean existsByRole(Role var1);
}

