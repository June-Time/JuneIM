package com.june.im.ai.config;

import com.june.im.interceptor.AiJwtInterceptor;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
@RequiredArgsConstructor
public class AiWebConfig implements WebMvcConfigurer {

    private final AiJwtInterceptor aiJwtInterceptor;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(aiJwtInterceptor)
                .addPathPatterns("/**")
                .excludePathPatterns(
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
