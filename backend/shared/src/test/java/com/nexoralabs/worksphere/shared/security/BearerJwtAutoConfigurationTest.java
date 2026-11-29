package com.nexoralabs.worksphere.shared.security;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.web.servlet.FilterRegistrationBean;

class BearerJwtAutoConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(BearerJwtAutoConfiguration.class));

    @Test
    void jwtAuthenticationIsDisabledByDefault() {
        contextRunner.run(context -> assertThat(context).doesNotHaveBean(BearerJwtAuthenticationFilter.class));
    }

    @Test
    void optInCreatesFilterWithoutServletRegistration() {
        contextRunner.withPropertyValues(
                "worksphere.security.jwt.enabled=true",
                "auth.jwt.secret=shared-test-secret-that-is-at-least-32-characters")
                .run(context -> {
                    assertThat(context).hasSingleBean(BearerJwtAuthenticationFilter.class);
                    assertThat(context.getBean(FilterRegistrationBean.class).isEnabled()).isFalse();
                });
    }
}