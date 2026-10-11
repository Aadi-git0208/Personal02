/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  org.springframework.security.access.prepost.PreAuthorize
 *  org.springframework.web.bind.annotation.GetMapping
 *  org.springframework.web.bind.annotation.RestController
 */
package com.apexcare.auth.controller;

import java.util.Map;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class TestRoleController {
    @GetMapping(value={"/api/patient/test"})
    @PreAuthorize(value="hasRole('PATIENT')")
    public Map<String, String> patientTest() {
        return Map.of("message", "Patient access granted");
    }

    @GetMapping(value={"/api/doctor/test"})
    @PreAuthorize(value="hasRole('DOCTOR')")
    public Map<String, String> doctorTest() {
        return Map.of("message", "Doctor access granted");
    }

    @GetMapping(value={"/api/admin/test"})
    @PreAuthorize(value="hasRole('ADMIN')")
    public Map<String, String> adminTest() {
        return Map.of("message", "Admin access granted");
    }
}

