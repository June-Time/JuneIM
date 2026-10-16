package com.june.im.ai.config.properties;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

/**
 * 个人知识库配置；不生成包含密钥的 toString。
 */
@Getter
@Setter
@Validated
@ConfigurationProperties(prefix = "ai.knowledge")
public class AiKnowledgeProperties {

    private boolean enabled;

    @Positive
    private int chunkSize = 800;

    @Positive
    private int topK = 5;

    @DecimalMin("0.0")
    @DecimalMax("1.0")
    private double similarityThreshold = 0.6;

    @Valid
    private DashScope dashscope = new DashScope();

    @Valid
    private Redis redis = new Redis();

    @Getter
    @Setter
    public static class DashScope {
        @NotBlank
        private String apiKey;
        @NotBlank
        private String baseUrl = "https://dashscope.aliyuncs.com";
        @NotBlank
        private String model = "text-embedding-v4";
        @Positive
        private int dimensions = 1024;
        @NotNull
        private Duration connectTimeout = Duration.ofSeconds(10);
        @NotNull
        private Duration readTimeout = Duration.ofSeconds(120);
    }

    @Getter
    @Setter
    public static class Redis {
        @NotBlank
        private String indexName = "im-ai-knowledge";
        @NotBlank
        private String prefix = "im:ai:knowledge:chunk:";
    }
}
