package com.nexoralabs.worksphere.shared.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nexoralabs.worksphere.shared.api.ApiErrorResponse;
import java.io.IOException;
import java.time.Instant;
import java.util.List;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@AutoConfiguration
@ConditionalOnClass(name = {
        "org.springframework.security.core.context.SecurityContextHolder",
        "org.springframework.web.filter.OncePerRequestFilter",
        "org.springframework.security.config.annotation.web.builders.HttpSecurity",
        "org.springframework.security.web.SecurityFilterChain"
})
@ConditionalOnProperty(prefix = "worksphere.security.jwt", name = "enabled", havingValue = "true")
@EnableConfigurationProperties(AuthJwtProperties.class)
public class BearerJwtAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    BearerJwtAuthenticationFilter bearerJwtAuthenticationFilter(AuthJwtProperties properties) {
        return new BearerJwtAuthenticationFilter(properties.getSecret());
    }

    @Bean
    FilterRegistrationBean<BearerJwtAuthenticationFilter> bearerJwtFilterServletRegistration(
            BearerJwtAuthenticationFilter filter) {
        FilterRegistrationBean<BearerJwtAuthenticationFilter> registration = new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }

        @Bean
        @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
        @ConditionalOnMissingBean(AuthenticationEntryPoint.class)
        AuthenticationEntryPoint apiAuthenticationEntryPoint(ObjectMapper objectMapper) {
        return (request, response, exception) -> writeSecurityError(
            objectMapper, request, response, HttpStatus.UNAUTHORIZED, "UNAUTHORIZED",
            "Authentication is required");
        }

        @Bean
        @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
        @ConditionalOnMissingBean(AccessDeniedHandler.class)
        AccessDeniedHandler apiAccessDeniedHandler(ObjectMapper objectMapper) {
        return (request, response, exception) -> writeSecurityError(
            objectMapper, request, response, HttpStatus.FORBIDDEN, "FORBIDDEN",
            "Access is denied");
        }

        @Bean
        @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
        @ConditionalOnMissingBean(SecurityFilterChain.class)
        SecurityFilterChain bearerJwtSecurityFilterChain(
            HttpSecurity http,
            BearerJwtAuthenticationFilter bearerJwtAuthenticationFilter,
            AuthenticationEntryPoint apiAuthenticationEntryPoint,
            AccessDeniedHandler apiAccessDeniedHandler) throws Exception {
        return http
            .csrf(csrf -> csrf.disable())
            .formLogin(form -> form.disable())
            .httpBasic(basic -> basic.disable())
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .exceptionHandling(exceptions -> exceptions
                .authenticationEntryPoint(apiAuthenticationEntryPoint)
                .accessDeniedHandler(apiAccessDeniedHandler))
            .authorizeHttpRequests(authorize -> authorize
                .requestMatchers("/actuator/health", "/actuator/health/**").permitAll()
                .anyRequest().authenticated())
            .addFilterBefore(bearerJwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class)
            .build();
        }

        private static void writeSecurityError(
            ObjectMapper objectMapper,
            HttpServletRequest request,
            HttpServletResponse response,
            HttpStatus status,
            String errorCode,
            String message) throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        objectMapper.writeValue(response.getOutputStream(), new ApiErrorResponse(
            false,
            errorCode,
            message,
            Instant.now(),
            status.value(),
            request.getRequestURI(),
            List.of()));
        }
}