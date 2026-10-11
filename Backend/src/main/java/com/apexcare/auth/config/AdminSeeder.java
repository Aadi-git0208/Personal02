/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  org.slf4j.Logger
 *  org.slf4j.LoggerFactory
 *  org.springframework.beans.factory.annotation.Value
 *  org.springframework.boot.CommandLineRunner
 *  org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
 *  org.springframework.security.crypto.password.PasswordEncoder
 *  org.springframework.stereotype.Component
 */
package com.apexcare.auth.config;

import com.apexcare.auth.model.Role;
import com.apexcare.auth.model.User;
import com.apexcare.auth.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name={"app.admin.seed"}, havingValue="true", matchIfMissing=true)
public class AdminSeeder
implements CommandLineRunner {
    private static final Logger log = LoggerFactory.getLogger(AdminSeeder.class);
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final String adminName;
    private final String adminEmail;
    private final String adminPassword;

    public AdminSeeder(UserRepository userRepository, PasswordEncoder passwordEncoder, @Value(value="${app.admin.name}") String adminName, @Value(value="${app.admin.email}") String adminEmail, @Value(value="${app.admin.password}") String adminPassword) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.adminName = adminName;
        this.adminEmail = adminEmail;
        this.adminPassword = adminPassword;
    }

    public void run(String ... args) {
        if (this.userRepository.existsByRole(Role.ADMIN)) {
            log.info("Admin user already exists. Skipping seed.");
            return;
        }
        if (this.adminEmail == null || this.adminEmail.isBlank() || this.adminPassword == null || this.adminPassword.isBlank()) {
            log.warn("Admin seed skipped because ADMIN_EMAIL or ADMIN_PASSWORD is not configured.");
            return;
        }
        String email = this.adminEmail.trim().toLowerCase();
        if (this.userRepository.existsByEmail(email)) {
            log.warn("Admin seed skipped because the configured admin email is already registered.");
            return;
        }
        User admin = new User();
        admin.setName(this.adminName == null || this.adminName.isBlank() ? "Administrator" : this.adminName.trim());
        admin.setEmail(email);
        admin.setPassword(this.passwordEncoder.encode((CharSequence)this.adminPassword));
        admin.setRole(Role.ADMIN);
        this.userRepository.save(admin);
        log.info("Initial admin user created for email {}", (Object)email);
    }
}

