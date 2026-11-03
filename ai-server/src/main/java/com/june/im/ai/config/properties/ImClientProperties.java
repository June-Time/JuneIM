package com.june.im.ai.config.properties;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Data
@ConfigurationProperties(prefix = "im.client")
public class ImClientProperties {
    private String baseUrl = "http://localhost:8080";
}
