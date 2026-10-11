package com.medicurex.order.client;

import feign.RequestInterceptor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;

public class PharmacyStockFeignConfig {

    @Bean
    public RequestInterceptor pharmacyInternalTokenInterceptor(
            @Value("${app.pharmacy.internal-token:}") String token
    ) {
        return template -> {
            if (token != null && !token.isBlank()) {
                template.header("X-Internal-Token", token);
            }
        };
    }
}
