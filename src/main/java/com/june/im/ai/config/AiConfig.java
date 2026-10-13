package com.june.im.ai.config;

import com.june.im.ai.config.properties.AiProperties;
import com.june.im.ai.config.properties.DeepSeekProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.deepseek.DeepSeekChatModel;
import org.springframework.ai.deepseek.DeepSeekChatOptions;
import org.springframework.ai.deepseek.api.DeepSeekApi;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.retry.RetryPolicy;
import org.springframework.core.retry.RetryTemplate;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.http.client.reactive.JdkClientHttpConnector;
import org.springframework.web.client.DefaultResponseErrorHandler;
import org.springframework.web.client.RestClient;
import org.springframework.web.reactive.function.client.WebClient;

import java.net.http.HttpClient;

/**
 * AI 框架基础设施。仅在 ai.enabled=true 时创建 Bean。
 * 模型和客户端的初始化不会访问 DeepSeek。
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(prefix = "ai", name = "enabled", havingValue = "true")
@EnableConfigurationProperties({AiProperties.class, DeepSeekProperties.class})
@Slf4j
public class AiConfig {

    private final DeepSeekProperties deepSeekProperties;

    private final String systemPrompt;

    public AiConfig(DeepSeekProperties deepSeekProperties) {
        this.deepSeekProperties = deepSeekProperties;
        this.systemPrompt = loadSystemPrompt();
    }

    @Bean
    public HttpClient deepSeekHttpClient() {
        return HttpClient.newBuilder()
                .connectTimeout(deepSeekProperties.getConnectTimeout())
                .build();
    }

    @Bean
    public DeepSeekApi deepSeekApi(HttpClient httpClient) {
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(deepSeekProperties.getReadTimeout());

        // DeepSeekApi 同时需要同步与响应式客户端；本轮仅使用同步调用。
        JdkClientHttpConnector connector = new JdkClientHttpConnector(httpClient);
        connector.setReadTimeout(deepSeekProperties.getReadTimeout());

        return DeepSeekApi.builder()
                .baseUrl(deepSeekProperties.getBaseUrl().strip())
                .apiKey(deepSeekProperties.getApiKey().strip())
                .restClientBuilder(RestClient.builder().requestFactory(requestFactory))
                .webClientBuilder(WebClient.builder().clientConnector(connector))
                // 避免框架默认错误处理器将供应方的原始错误正文写入日志。
                .responseErrorHandler(new DefaultResponseErrorHandler())
                .build();
    }

    @Bean
    public DeepSeekChatModel deepSeekChatModel(DeepSeekApi deepSeekApi) {
        DeepSeekChatOptions options = DeepSeekChatOptions.builder()
                .model(deepSeekProperties.getModel().strip())
                .temperature(deepSeekProperties.getTemperature())
                .maxTokens(deepSeekProperties.getMaxTokens())
                .internalToolExecutionEnabled(false)
                .build();

        return DeepSeekChatModel.builder()
                .deepSeekApi(deepSeekApi)
                .defaultOptions(options)
                // maxRetries=0 表示执行一次请求，不进行模型调用的自动重试。
                .retryTemplate(new RetryTemplate(RetryPolicy.withMaxRetries(0)))
                .build();
    }

    @Bean
    public ChatClient deepSeekChatClient(DeepSeekChatModel chatModel) {
        ChatClient chatClient = ChatClient.builder(chatModel)
                .defaultSystem(systemPrompt)
                .build();

        log.info("DeepSeekChatClient配置完成");

        return chatClient;
    }


    private static String loadSystemPrompt() {
        return """
                你是 JuneIM 的 AI 工具助手，默认使用中文，给出清晰、准确的回答。
                根据本轮用户消息回答，不假定已读取历史消息。
                会话记忆、长期记忆、自动摘要、工具和资料检索由后续业务模块接入。
                没有真实的工具执行结果时，不得声称已经创建待办、查询用户、保存记忆或执行其他业务操作。
                没有提供资料或检索结果时，不得声称已经读取文件或知识库，也不得编造来源。
                对于缺少依据的内容应说明不确定性，必要时请用户补充信息。
                """;
    }
}
