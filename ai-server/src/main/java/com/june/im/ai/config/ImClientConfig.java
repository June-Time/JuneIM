package com.june.im.ai.config;

import com.june.im.ai.config.properties.ImClientProperties;
import com.june.im.ai.im.HttpImQueryClient;
import com.june.im.ai.im.ImQueryClient;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(ImClientProperties.class)
public class ImClientConfig {

    @Bean
    public RestClient imRestClient(ImClientProperties properties) {
        return RestClient.builder().baseUrl(properties.getBaseUrl().strip()).build();
    }

    @Bean
    public ImQueryClient imQueryClient(RestClient imRestClient) {
        return new HttpImQueryClient(imRestClient);
    }
}
