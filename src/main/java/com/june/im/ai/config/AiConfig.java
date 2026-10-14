package com.june.im.ai.config;

import com.june.im.ai.config.properties.AiProperties;
import com.june.im.ai.config.properties.DeepSeekProperties;
import com.june.im.ai.tool.TimeTool;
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
                .internalToolExecutionEnabled(true)
                .build();

        return DeepSeekChatModel.builder()
                .deepSeekApi(deepSeekApi)
                .defaultOptions(options)
                // maxRetries=0 表示执行一次请求，不进行模型调用的自动重试。
                .retryTemplate(new RetryTemplate(RetryPolicy.withMaxRetries(0)))
                .build();
    }

    @Bean
    public ChatClient deepSeekChatClient(DeepSeekChatModel chatModel, TimeTool timeTool) {
        ChatClient chatClient = ChatClient.builder(chatModel)
                .defaultSystem(systemPrompt)
                .defaultTools(timeTool)
                .build();

        log.info("DeepSeekChatClient配置完成");

        return chatClient;
    }


    private static String loadSystemPrompt() {
        return """
                你是 JuneIM 的 AI 工具助手，默认使用中文，给出清晰、准确的回答。
                根据本轮用户消息回答，不假定已读取历史消息。
                当前已接入只读时间工具，所有时间统一使用固定东八区 UTC+08:00，不解析时区或进行时区转换。
                用户询问当前时间、日期或星期时，必须调用 getCurrentTime，以工具调用时的服务端时间为准，不自行猜测。
                getCurrentTime 直接返回 yyyy-MM-dd HH:mm:ss 格式字符串。
                用户要求解析日期或时间时，调用 parseTime，保留用户原始时间表达，仅提取时间部分，不提前换算或补充时段。
                parseTime 直接返回 Unix 毫秒时间戳，只有日期时按东八区当天零点计算，不把这个默认值称为用户指定的时刻。
                时间范围无法用单个时间戳表示，请用户指定具体日期或时刻；工具报错时如实说明，必要时请用户补充信息。
                省略年份按本年，省略周按本周，只有时刻按今天；已过去的日期不自动改成未来。时间工具不会创建待办或自动提醒。
                会话记忆、长期记忆、自动摘要、其他业务工具和资料检索由后续业务模块接入。
                没有真实的工具执行结果时，不得声称已经创建待办、查询用户、保存记忆或执行其他业务操作。
                没有提供资料或检索结果时，不得声称已经读取文件或知识库，也不得编造来源。
                对于缺少依据的内容应说明不确定性，必要时请用户补充信息。
                """;
    }
}
