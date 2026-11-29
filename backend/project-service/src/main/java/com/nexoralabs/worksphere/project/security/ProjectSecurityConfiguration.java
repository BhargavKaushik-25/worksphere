package com.nexoralabs.worksphere.project.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nexoralabs.worksphere.shared.security.BearerJwtAuthenticationFilter;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestTemplate;

@Configuration
public class ProjectSecurityConfiguration {
    @Bean
    RestTemplate projectUserServiceRestTemplate(
            @Value("${user-service.connect-timeout}") Duration connectTimeout,
            @Value("${user-service.read-timeout}") Duration readTimeout) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(timeoutMillis(connectTimeout, "connect"));
        requestFactory.setReadTimeout(timeoutMillis(readTimeout, "read"));
        return new RestTemplate(requestFactory);
    }

    private int timeoutMillis(Duration timeout, String name) {
        long millis;
        try {
            millis = timeout.toMillis();
        } catch (ArithmeticException exception) {
            throw new IllegalArgumentException("User Service " + name + " timeout is out of range", exception);
        }
        if (millis < 1 || millis > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("User Service " + name + " timeout must be between 1ms and 2147483647ms");
        }
        return (int) millis;
    }

    @Bean
    ProjectUserContextFilter projectUserContextFilter(RestTemplate projectUserServiceRestTemplate,
            ObjectMapper objectMapper, @Value("${user-service.url}") String userServiceUrl) {
        return new ProjectUserContextFilter(projectUserServiceRestTemplate, objectMapper, userServiceUrl);
    }

    @Bean
    SecurityFilterChain projectSecurityFilterChain(HttpSecurity http,
            BearerJwtAuthenticationFilter bearerJwtAuthenticationFilter,
            ProjectUserContextFilter projectUserContextFilter,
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
                .addFilterAfter(projectUserContextFilter, BearerJwtAuthenticationFilter.class)
                .build();
    }
}