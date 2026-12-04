package com.elyashevich.utills.configuration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.elyashevich.utills.auth.JwtService;
import com.elyashevich.utills.cache.CacheService;
import com.elyashevich.utills.session.UserSessionService;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.FilteredClassLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;

class JwtAutoConfigurationTest {

    @Test
    void startsWithoutServletApiWhenAuthenticationIsConfigured() {
        new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(JwtAutoConfiguration.class))
            .withClassLoader(new FilteredClassLoader("jakarta.servlet"))
            .withPropertyValues(
                "app.auth.access-secret=test-only-key-with-at-least-thirty-two-bytes",
                "app.auth.refresh-secret=test-only-key-with-at-least-thirty-two-bytes")
            .withBean(CacheService.class, () -> mock(CacheService.class))
            .run(context -> {
                assertThat(context).hasNotFailed();
                assertThat(context).hasSingleBean(JwtService.class);
                assertThat(context).doesNotHaveBean(UserSessionService.class);
            });
    }

    @Test
    void createsUserSessionsInServletApplication() {
        new WebApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(JwtAutoConfiguration.class))
            .withPropertyValues(
                "app.auth.access-secret=test-only-key-with-at-least-thirty-two-bytes",
                "app.auth.refresh-secret=test-only-key-with-at-least-thirty-two-bytes")
            .withBean(CacheService.class, () -> mock(CacheService.class))
            .withBean(HttpServletRequest.class, () -> mock(HttpServletRequest.class))
            .run(context -> {
                assertThat(context).hasNotFailed();
                assertThat(context).hasSingleBean(UserSessionService.class);
            });
    }
}
