/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  jakarta.persistence.AttributeConverter
 *  jakarta.persistence.Converter
 */
package com.apexcare.auth.model;

import com.apexcare.auth.model.Role;
import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

@Converter(autoApply=false)
public class RoleConverter
implements AttributeConverter<Role, String> {
    public String convertToDatabaseColumn(Role role) {
        return role == null ? null : role.toValue();
    }

    public Role convertToEntityAttribute(String dbData) {
        return dbData == null ? null : Role.fromValue(dbData);
    }
}

