package com.ssns.config;

import com.ssns.onboarding.AdminAuthenticator;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** Registers the admin-key check on every /api/v1/admin/** route. */
@Configuration
public class AdminWebConfig implements WebMvcConfigurer {

    private final AdminAuthenticator adminAuthenticator;

    public AdminWebConfig(AdminAuthenticator adminAuthenticator) {
        this.adminAuthenticator = adminAuthenticator;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(adminAuthenticator).addPathPatterns(AdminAuthenticator.ADMIN_PATH_PATTERN);
    }
}
