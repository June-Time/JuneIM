package com.june.im.ai.config.properties;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * DeepSeek 接入配置。避免使用 @Data 或 @ToString，防止密钥进入日志。
 */
@Getter
@Setter
@ConfigurationProperties(prefix = "ai.deepseek")
public class DeepSeekProperties {

    private String apiKey;

    private String baseUrl = "https://api.deepseek.com";

    private String model = "deepseek-flash";

    private Double temperature = 0.7;

    private Integer maxTokens = 2048;

    private Duration connectTimeout = Duration.ofSeconds(10);

    private Duration readTimeout = Duration.ofSeconds(120);
}
