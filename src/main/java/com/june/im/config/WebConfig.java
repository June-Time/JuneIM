package com.june.im.config;

import com.june.im.interceptor.JwtInterceptor;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
@RequiredArgsConstructor
public class WebConfig implements WebMvcConfigurer {

    private final JwtInterceptor jwtInterceptor;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(jwtInterceptor)
                .addPathPatterns("/**")
                .excludePathPatterns(
                        "/login",
                        "/register",
                        "/refresh",
                        "/doc.html",
                        "/favicon.ico",
                        "/knife4j/**",
                        "/knife4j-ui/**",
                        "/v3/api-docs",
                        "/v3/api-docs/**",
                        "/webjars/**"
                );
    }
}
