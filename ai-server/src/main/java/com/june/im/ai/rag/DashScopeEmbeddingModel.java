package com.june.im.ai.rag;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.june.im.ai.config.properties.AiKnowledgeProperties;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;
import org.springframework.web.client.RestClient;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

/**
 * DashScope 原生稠密向量接口适配。入库使用 document，检索使用 query，不自动重试。
 */
public class DashScopeEmbeddingModel implements EmbeddingModel {

    private static final int BATCH_SIZE = 10;
    private final RestClient restClient;
    private final AiKnowledgeProperties.DashScope properties;

    public DashScopeEmbeddingModel(RestClient restClient, AiKnowledgeProperties.DashScope properties) {
        this.restClient = restClient;
        this.properties = properties;
    }

    @Override
    public EmbeddingResponse call(EmbeddingRequest request) {
        return embedTexts(request.getInstructions(), "document");
    }

    @Override
    public float[] embed(Document document) {
        return embedTexts(List.of(document.getText()), "document").getResult().getOutput();
    }

    @Override
    public float[] embed(String text) {
        return embedTexts(List.of(text), "query").getResult().getOutput();
    }

    @Override
    public int dimensions() {
        // Redis 初始化索引只读取配置，不调用 Embedding API。
        return properties.getDimensions();
    }

    private EmbeddingResponse embedTexts(List<String> texts, String textType) {
        List<Embedding> embeddings = new ArrayList<>(texts.size());
        for (int offset = 0; offset < texts.size(); offset += BATCH_SIZE) {
            List<String> batch = texts.subList(offset, Math.min(offset + BATCH_SIZE, texts.size()));
            Map<String, Object> body = Map.of(
                    "model", properties.getModel(),
                    "input", Map.of("texts", batch),
                    "parameters", Map.of("text_type", textType,
                            "dimension", dimensions(), "output_type", "dense"));
            DashScopeResponse response = restClient.post()
                    .uri("/api/v1/services/embeddings/text-embedding/text-embedding")
                    .body(body).retrieve().body(DashScopeResponse.class);
            if (response == null || response.output() == null || response.output().embeddings() == null
                    || response.output().embeddings().size() != batch.size()) {
                throw new IllegalStateException("DashScope 返回的向量数量与输入不一致");
            }
            Embedding[] ordered = new Embedding[batch.size()];
            for (Vector vector : response.output().embeddings()) {
                Integer index = vector.text_index();
                if (index == null || index < 0 || index >= batch.size() || ordered[index] != null
                        || vector.embedding() == null || vector.embedding().length != dimensions()) {
                    throw new IllegalStateException("DashScope 返回的向量索引或维度无效");
                }
                ordered[index] = new Embedding(vector.embedding(), offset + index);
            }
            embeddings.addAll(Arrays.asList(ordered));
        }
        return new EmbeddingResponse(embeddings);
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record DashScopeResponse(Output output) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Output(List<Vector> embeddings) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Vector(Integer text_index, float[] embedding) {
    }
}
