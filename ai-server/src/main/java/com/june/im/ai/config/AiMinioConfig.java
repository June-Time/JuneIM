package com.june.im.ai.config;

import com.june.im.config.properties.MinioProperties;
import io.minio.MinioClient;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** AI 服务读取知识库文件时使用的 MinIO 客户端。 */
@Configuration(proxyBeanMethods = false)
public class AiMinioConfig {

    @Bean
    public MinioClient minioClient(MinioProperties properties) {
        return MinioClient.builder()
                .endpoint(properties.getEndpoint())
                .credentials(properties.getAccessKey(), properties.getSecretKey())
                .build();
    }
}
