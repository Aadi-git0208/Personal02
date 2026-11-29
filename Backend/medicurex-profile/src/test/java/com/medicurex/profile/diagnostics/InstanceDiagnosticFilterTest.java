package com.medicurex.profile.diagnostics;

import jakarta.servlet.ServletException;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.io.IOException;

import static org.assertj.core.api.Assertions.assertThat;

class InstanceDiagnosticFilterTest {

    @Test
    void addsApplicationNameAndPortToResponseAndContinuesFilterChain() throws ServletException, IOException {
        InstanceDiagnosticFilter filter = new InstanceDiagnosticFilter("profile-service", "8182");
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/profiles/doctor/directory");
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(request, response, chain);

        assertThat(response.getHeader("X-Medicurex-Instance")).isEqualTo("profile-service:8182");
        assertThat(chain.getRequest()).isSameAs(request);
    }
}
