/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  jakarta.validation.Constraint
 *  jakarta.validation.Payload
 */
package com.apexcare.auth.dto.validation;

import com.apexcare.auth.dto.validation.PublicRoleValidator;
import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Documented
@Constraint(validatedBy={PublicRoleValidator.class})
@Target(value={ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT})
@Retention(value=RetentionPolicy.RUNTIME)
public @interface PublicRole {
    public String message() default "Admin accounts cannot be created through public registration";

    public Class<?>[] groups() default {};

    public Class<? extends Payload>[] payload() default {};
}

