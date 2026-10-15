package com.june.im.ai.config.properties;

import jakarta.validation.constraints.Positive;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * 进程内记忆压缩阈值与摘要输出预算，均使用本地估算 Token。
 */
@Getter
@Setter
@Validated
@ConfigurationProperties(prefix = "ai.memory")
public class AiMemoryProperties {

    @Positive
    private int maxTokenLimit = 6000;

    @Positive
    private int summaryMaxTokens = 1024;

}
