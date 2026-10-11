/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  jakarta.validation.ConstraintValidator
 *  jakarta.validation.ConstraintValidatorContext
 */
package com.apexcare.auth.dto.validation;

import com.apexcare.auth.dto.validation.PublicRole;
import com.apexcare.auth.model.Role;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

public class PublicRoleValidator
implements ConstraintValidator<PublicRole, Role> {
    public boolean isValid(Role role, ConstraintValidatorContext context) {
        if (role == null) {
            return true;
        }
        return role == Role.PATIENT || role == Role.DOCTOR;
    }
}

