package com.june.im.ai.config;

import com.june.im.ai.config.properties.AiKnowledgeProperties;
import com.june.im.ai.knowledge.VectorStoreService;
import com.june.im.ai.knowledge.WordDocumentProcessor;
import com.june.im.ai.rag.DashScopeEmbeddingModel;
import com.june.im.ai.tool.KnowledgeTool;
import com.june.im.ai.tool.file.FileUploadMemory;
import com.june.im.config.properties.MinioProperties;
import io.minio.MinioClient;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.ai.vectorstore.redis.RedisVectorStore;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.data.redis.autoconfigure.DataRedisConnectionDetails;
import org.springframework.boot.data.redis.autoconfigure.DataRedisProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import redis.clients.jedis.DefaultJedisClientConfig;
import redis.clients.jedis.HostAndPort;
import redis.clients.jedis.JedisPooled;

import java.net.URI;
import java.net.http.HttpClient;

/**
 * 双开关启用知识库，关闭时不校验 DashScope 密钥或初始化知识索引。
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = {"ai.enabled", "ai.knowledge.enabled"}, havingValue = "true")
@EnableConfigurationProperties(AiKnowledgeProperties.class)
public class KnowledgeConfig {

    @Bean
    public DashScopeEmbeddingModel dashScopeEmbeddingModel(AiKnowledgeProperties properties) {
        AiKnowledgeProperties.DashScope dashscope = properties.getDashscope();
        URI baseUrl = URI.create(dashscope.getBaseUrl());

        HttpClient httpClient = HttpClient.newBuilder().connectTimeout(dashscope.getConnectTimeout()).build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
        factory.setReadTimeout(dashscope.getReadTimeout());
        RestClient client = RestClient.builder().baseUrl(baseUrl.toString()).requestFactory(factory)
                .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + dashscope.getApiKey().strip())
                .defaultHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE).build();
        return new DashScopeEmbeddingModel(client, dashscope);
    }

    @Bean(destroyMethod = "close")
    public JedisPooled knowledgeRedisClient(DataRedisConnectionDetails connection, DataRedisProperties properties) {
        DataRedisConnectionDetails.Standalone server = connection.getStandalone();
        DefaultJedisClientConfig.Builder config = DefaultJedisClientConfig.builder()
                .database(0).user(connection.getUsername()).password(connection.getPassword())
                .ssl(properties.getSsl().isEnabled());
        if (connection.getSslBundle() != null) {
            config.ssl(true).sslSocketFactory(connection.getSslBundle().createSslContext().getSocketFactory());
        }
        if (properties.getConnectTimeout() != null) {
            config.connectionTimeoutMillis(Math.toIntExact(properties.getConnectTimeout().toMillis()));
        }
        if (properties.getTimeout() != null) {
            config.socketTimeoutMillis(Math.toIntExact(properties.getTimeout().toMillis()));
        }
        return new JedisPooled(new HostAndPort(server.getHost(), server.getPort()), config.build());
    }

    @Bean
    public RedisVectorStore knowledgeVectorStore(JedisPooled jedis, DashScopeEmbeddingModel embeddingModel,
                                                 AiKnowledgeProperties properties) {
        return RedisVectorStore.builder(jedis, embeddingModel)
                .indexName(properties.getRedis().getIndexName()).prefix(properties.getRedis().getPrefix())
                .vectorAlgorithm(RedisVectorStore.Algorithm.HNSW)
                .distanceMetric(RedisVectorStore.DistanceMetric.COSINE)
                .metadataFields(RedisVectorStore.MetadataField.tag("userId"),
                        RedisVectorStore.MetadataField.tag("fileKey"),
                        RedisVectorStore.MetadataField.text("fileName"),
                        RedisVectorStore.MetadataField.numeric("chunkIndex"))
                .initializeSchema(true).build();
    }

    @Bean
    public WordDocumentProcessor wordDocumentProcessor(MinioClient minioClient, MinioProperties minioProperties,
                                                       AiKnowledgeProperties properties) {
        TokenTextSplitter splitter = TokenTextSplitter.builder().withChunkSize(properties.getChunkSize())
                .withMinChunkSizeChars(1).withMinChunkLengthToEmbed(0)
                .withMaxNumChunks(Integer.MAX_VALUE).withKeepSeparator(true).build();
        return new WordDocumentProcessor(minioClient, minioProperties, splitter);
    }

    @Bean
    public VectorStoreService vectorStoreService(RedisVectorStore vectorStore, JedisPooled jedis,
                                                AiKnowledgeProperties properties) {
        return new VectorStoreService(vectorStore, jedis, properties);
    }

    @Bean
    public KnowledgeTool knowledgeTool(FileUploadMemory fileUploadMemory, WordDocumentProcessor processor,
                                       VectorStoreService vectorStoreService) {
        return new KnowledgeTool(fileUploadMemory, processor, vectorStoreService);
    }
}
