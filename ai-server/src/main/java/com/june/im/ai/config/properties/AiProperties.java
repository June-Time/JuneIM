package com.june.im.ai.config.properties;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * AI 模块基础配置，由启用后的 AiConfig 注册。
 */
@Getter
@Setter
@ConfigurationProperties(prefix = "ai")
public class AiProperties {

    private boolean enabled = false;
}
