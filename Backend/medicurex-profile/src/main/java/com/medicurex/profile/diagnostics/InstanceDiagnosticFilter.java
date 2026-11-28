package com.medicurex.profile.diagnostics;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/** Adds an instance marker to responses only when explicitly enabled for local diagnostics. */
@Component
@ConditionalOnProperty(prefix = "app.instance-diagnostics", name = "enabled", havingValue = "true")
public class InstanceDiagnosticFilter extends OncePerRequestFilter {

    private static final String INSTANCE_HEADER = "X-Medicurex-Instance";
    private final String instanceId;

    public InstanceDiagnosticFilter(
            @Value("${spring.application.name:profile-service}") String applicationName,
            @Value("${server.port:unknown}") String serverPort
    ) {
        this.instanceId = applicationName + ":" + serverPort;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        response.setHeader(INSTANCE_HEADER, instanceId);
        filterChain.doFilter(request, response);
    }
}
