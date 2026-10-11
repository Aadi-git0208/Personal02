/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  com.fasterxml.jackson.databind.exc.InvalidFormatException
 *  jakarta.validation.ConstraintViolationException
 *  org.slf4j.Logger
 *  org.slf4j.LoggerFactory
 *  org.springframework.http.HttpStatus
 *  org.springframework.http.HttpStatusCode
 *  org.springframework.http.ResponseEntity
 *  org.springframework.http.converter.HttpMessageNotReadableException
 *  org.springframework.security.access.AccessDeniedException
 *  org.springframework.security.core.AuthenticationException
 *  org.springframework.validation.FieldError
 *  org.springframework.web.bind.MethodArgumentNotValidException
 *  org.springframework.web.bind.annotation.ExceptionHandler
 *  org.springframework.web.bind.annotation.RestControllerAdvice
 */
package com.apexcare.auth.exception;

import com.apexcare.auth.dto.ApiErrorResponse;
import com.apexcare.auth.exception.ApiException;
import com.apexcare.auth.model.Role;
import com.fasterxml.jackson.databind.exc.InvalidFormatException;
import jakarta.validation.ConstraintViolationException;
import java.util.LinkedHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class GlobalExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(value={ApiException.class})
    public ResponseEntity<ApiErrorResponse> handleApiException(ApiException exception) {
        HttpStatus status = exception.getStatus();
        return ResponseEntity.status((HttpStatusCode)status).body(new ApiErrorResponse(status.value(), status.getReasonPhrase(), exception.getMessage()));
    }

    @ExceptionHandler(value={MethodArgumentNotValidException.class})
    public ResponseEntity<ApiErrorResponse> handleValidation(MethodArgumentNotValidException exception) {
        LinkedHashMap<String, String> fieldErrors = new LinkedHashMap<String, String>();
        for (FieldError fieldError : exception.getBindingResult().getFieldErrors()) {
            fieldErrors.putIfAbsent(fieldError.getField(), fieldError.getDefaultMessage());
        }
        HttpStatus status = HttpStatus.BAD_REQUEST;
        return ResponseEntity.status((HttpStatusCode)status).body(new ApiErrorResponse(status.value(), status.getReasonPhrase(), "Validation failed", fieldErrors));
    }

    @ExceptionHandler(value={ConstraintViolationException.class})
    public ResponseEntity<ApiErrorResponse> handleConstraintViolation(ConstraintViolationException exception) {
        LinkedHashMap<String, String> fieldErrors = new LinkedHashMap<String, String>();
        exception.getConstraintViolations().forEach(violation -> {
            String field = violation.getPropertyPath().toString();
            fieldErrors.putIfAbsent(field, violation.getMessage());
        });
        HttpStatus status = HttpStatus.BAD_REQUEST;
        return ResponseEntity.status((HttpStatusCode)status).body(new ApiErrorResponse(status.value(), status.getReasonPhrase(), "Validation failed", fieldErrors));
    }

    @ExceptionHandler(value={HttpMessageNotReadableException.class})
    public ResponseEntity<ApiErrorResponse> handleUnreadable(HttpMessageNotReadableException exception) {
        IllegalArgumentException illegalArgumentException;
        InvalidFormatException invalidFormatException;
        String message = "Invalid request body";
        Throwable cause = exception.getMostSpecificCause();
        if (cause instanceof InvalidFormatException && (invalidFormatException = (InvalidFormatException)cause).getTargetType() == Role.class) {
            message = "Invalid role. Allowed public roles are patient and doctor";
        } else if (cause instanceof IllegalArgumentException && (illegalArgumentException = (IllegalArgumentException)cause).getMessage() != null && illegalArgumentException.getMessage().startsWith("Invalid role")) {
            message = "Invalid role. Allowed public roles are patient and doctor";
        }
        HttpStatus status = HttpStatus.BAD_REQUEST;
        return ResponseEntity.status((HttpStatusCode)status).body(new ApiErrorResponse(status.value(), status.getReasonPhrase(), message));
    }

    @ExceptionHandler(value={AuthenticationException.class})
    public ResponseEntity<ApiErrorResponse> handleAuthentication(AuthenticationException exception) {
        HttpStatus status = HttpStatus.UNAUTHORIZED;
        return ResponseEntity.status((HttpStatusCode)status).body(new ApiErrorResponse(status.value(), status.getReasonPhrase(), "Authentication required"));
    }

    @ExceptionHandler(value={AccessDeniedException.class})
    public ResponseEntity<ApiErrorResponse> handleAccessDenied(AccessDeniedException exception) {
        HttpStatus status = HttpStatus.FORBIDDEN;
        return ResponseEntity.status((HttpStatusCode)status).body(new ApiErrorResponse(status.value(), status.getReasonPhrase(), "Access denied"));
    }

    @ExceptionHandler(value={Exception.class})
    public ResponseEntity<ApiErrorResponse> handleGeneric(Exception exception) {
        log.error("Unhandled exception", (Throwable)exception);
        HttpStatus status = HttpStatus.INTERNAL_SERVER_ERROR;
        return ResponseEntity.status((HttpStatusCode)status).body(new ApiErrorResponse(status.value(), status.getReasonPhrase(), "An unexpected error occurred"));
    }
}

