package com.agri.config;

import com.agri.security.SessionInterceptor;
import java.util.Arrays;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebConfig implements WebMvcConfigurer {

    private final String[] allowedOrigins;
    private final SessionInterceptor sessions;

    public WebConfig(@Value("${app.cors.allowed-origins}") String allowedOrigins, SessionInterceptor sessions) {
        this.sessions = sessions;
        this.allowedOrigins = Arrays.stream(allowedOrigins.split(","))
                .map(String::trim)
                .filter(origin -> !origin.isEmpty())
                .toArray(String[]::new);
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(sessions).addPathPatterns("/api/**")
                .excludePathPatterns("/api/health", "/api/auth/captcha", "/api/auth/login",
                        "/api/public/traces/{traceCode}", "/api/gateway/**");
    }

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/api/**")
                .allowedOrigins(allowedOrigins)
                .allowedMethods("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS")
                .allowedHeaders("Accept", "Authorization", "Content-Type")
                .exposedHeaders("Content-Disposition")
                .maxAge(1800);
    }
}
