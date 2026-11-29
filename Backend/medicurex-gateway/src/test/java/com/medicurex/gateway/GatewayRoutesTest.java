package com.medicurex.gateway;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cloud.gateway.route.RouteDefinition;
import org.springframework.cloud.gateway.route.RouteDefinitionLocator;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = {
        "eureka.client.enabled=false",
        "spring.cloud.discovery.enabled=false",
        "spring.cloud.gateway.discovery.locator.enabled=false"
})
class GatewayRoutesTest {

    @Autowired
    private RouteDefinitionLocator routeDefinitionLocator;

    @Test
    void shouldExposeConfiguredRoutesForEveryBackendApi() {
        List<RouteDefinition> definitions = routeDefinitionLocator.getRouteDefinitions().collectList().block();
        assertThat(definitions).isNotNull();

        Map<String, RouteDefinition> routesById = definitions.stream()
                .collect(Collectors.toMap(RouteDefinition::getId, Function.identity()));

        assertRoute(routesById, "identity-service", "lb://medicurex-auth", "/api/auth/**");
        assertRoute(routesById, "profile-service", "lb://profile-service", "/api/profiles/**");
        assertRoute(routesById, "appointment-service", "lb://appointment-service", "/api/appointments/**");
        assertRoute(routesById, "chat-service", "lb://chat-service", "/api/chat/**");
        assertRoute(routesById, "prescription-service", "lb://prescription-service", "/api/prescriptions/**");
        assertRoute(routesById, "pharmacy-service", "lb://pharmacy-service", "/api/medicines/**");
        assertRoute(routesById, "order-service", "lb://order-service", "/api/orders/**");
    }

    private void assertRoute(
            Map<String, RouteDefinition> routesById,
            String routeId,
            String destination,
            String path
    ) {
        RouteDefinition route = routesById.get(routeId);
        assertThat(route).as("route %s", routeId).isNotNull();
        assertThat(route.getUri().toString()).isEqualTo(destination);
        assertThat(route.getPredicates())
                .anySatisfy(predicate -> assertThat(predicate.getArgs().values()).contains(path));
    }
}
