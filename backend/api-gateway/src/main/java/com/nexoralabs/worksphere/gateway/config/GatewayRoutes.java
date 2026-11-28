package com.nexoralabs.worksphere.gateway.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.cloud.gateway.route.builder.RouteLocatorBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;

@Configuration
public class GatewayRoutes {
    @Bean
    RouteLocator workSphereRoutes(RouteLocatorBuilder builder,
            @Value("${worksphere.services.auth.uri}") String authUri,
            @Value("${worksphere.services.user.uri}") String userUri,
            @Value("${worksphere.services.project.uri}") String projectUri,
            @Value("${worksphere.services.task.uri}") String taskUri) {
        return builder.routes()
                .route("auth-service", route -> route
                        .path("/api/v1/auth/login", "/api/v1/auth/refresh-token", "/api/v1/auth/logout", "/api/v1/auth/me")
                        .and().method(HttpMethod.GET, HttpMethod.POST)
                        .uri(authUri))
                .route("user-service", route -> route
                        .path("/api/v1/organizations", "/api/v1/organizations/{organizationId}/employees",
                                "/api/v1/organizations/{organizationId}/departments", "/api/v1/employees/{employeeId}",
                                "/api/v1/employees/me", "/api/v1/employees/{employeeId}/departments/{departmentId}",
                                "/api/v1/employees/{employeeId}/teams/{teamId}", "/api/v1/departments/{departmentId}/teams")
                        .and().method(HttpMethod.GET, HttpMethod.POST, HttpMethod.PATCH)
                        .uri(userUri))
                .route("project-service", route -> route
                        .path("/api/v1/projects", "/api/v1/projects/{projectId}",
                                "/api/v1/projects/{projectId}/status", "/api/v1/projects/{projectId}/manager/{managerId}",
                                "/api/v1/projects/{projectId}/members")
                        .and().method(HttpMethod.GET, HttpMethod.POST, HttpMethod.PATCH)
                        .uri(projectUri))
                .route("task-service", route -> route
                        .path("/api/v1/tasks", "/api/v1/tasks/{taskId}", "/api/v1/tasks/{taskId}/assign",
                                "/api/v1/tasks/{taskId}/status", "/api/v1/tasks/{taskId}/progress",
                                "/api/v1/tasks/{taskId}/history")
                        .and().method(HttpMethod.GET, HttpMethod.POST, HttpMethod.PUT, HttpMethod.PATCH)
                        .uri(taskUri))
                .build();
    }
}