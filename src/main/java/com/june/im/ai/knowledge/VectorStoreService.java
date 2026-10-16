package com.june.im.ai.knowledge;

import cn.hutool.crypto.digest.DigestUtil;
import com.june.im.ai.config.properties.AiKnowledgeProperties;
import com.june.im.ai.tool.knowledge.AiKnowledgeChunk;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.ai.vectorstore.redis.RedisVectorStore;
import redis.clients.jedis.JedisPooled;
import redis.clients.jedis.params.ScanParams;
import redis.clients.jedis.resps.ScanResult;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 所有检索和删除均限定服务端当前用户；替换与清空不承诺跨批次原子性。
 */
@RequiredArgsConstructor
public class VectorStoreService {

    private static final int WRITE_BATCH_SIZE = 10;
    private static final int SCAN_BATCH_SIZE = 100;
    private final RedisVectorStore vectorStore;
    private final JedisPooled jedis;
    private final AiKnowledgeProperties properties;

    public void replaceFile(Long userId, String fileName, List<Document> chunks) {
        String fileKey = fileKey(fileName);
        deleteMatching(userId + ":" + fileKey + ":*");
        for (int offset = 0; offset < chunks.size(); offset += WRITE_BATCH_SIZE) {
            List<Document> batch = new ArrayList<>();
            for (int i = offset; i < Math.min(offset + WRITE_BATCH_SIZE, chunks.size()); i++) {
                int chunkIndex = i + 1;
                batch.add(new Document(userId + ":" + fileKey + ":" + chunkIndex, chunks.get(i).getText(),
                        Map.of("userId", userId.toString(), "fileKey", fileKey,
                                "fileName", fileName, "chunkIndex", chunkIndex)));
            }
            vectorStore.add(batch);
        }
    }

    public List<AiKnowledgeChunk> query(Long userId, String query) {
        SearchRequest request = SearchRequest.builder().query(query)
                .topK(properties.getTopK()).similarityThreshold(properties.getSimilarityThreshold())
                .filterExpression(new FilterExpressionBuilder().eq("userId", userId.toString()).build())
                .build();
        return vectorStore.similaritySearch(request).stream()
                .sorted(Comparator.comparing(Document::getScore).reversed())
                .map(document -> new AiKnowledgeChunk((String) document.getMetadata().get("fileName"),
                        Integer.parseInt(document.getMetadata().get("chunkIndex").toString()),
                        document.getText(), document.getScore()))
                .toList();
    }

    public int clear(Long userId) {
        return deleteMatching(userId + ":*");
    }

    private int deleteMatching(String idPattern) {
        String prefix = properties.getRedis().getPrefix();
        ScanParams params = new ScanParams().match(escapeGlob(prefix) + idPattern).count(SCAN_BATCH_SIZE);
        String cursor = ScanParams.SCAN_POINTER_START;
        int count = 0;
        Set<String> deletedIds = new HashSet<>();
        do {
            ScanResult<String> page = jedis.scan(cursor, params);
            // SCAN 允许重复返回键；同一片段只删除一次。
            List<String> ids = page.getResult().stream().map(key -> key.substring(prefix.length()))
                    .filter(deletedIds::add).toList();
            // SCAN 的 count 是提示值，删除仍分为固定大小批次。
            for (int offset = 0; offset < ids.size(); offset += SCAN_BATCH_SIZE) {
                List<String> batch = ids.subList(offset, Math.min(offset + SCAN_BATCH_SIZE, ids.size()));
                vectorStore.delete(batch);
                count += batch.size();
            }
            cursor = page.getCursor();
        } while (!ScanParams.SCAN_POINTER_START.equals(cursor));
        return count;
    }

    private String escapeGlob(String value) {
        return value.replace("\\", "\\\\").replace("*", "\\*").replace("?", "\\?")
                .replace("[", "\\[").replace("]", "\\]");
    }

    private String fileKey(String fileName) {
        return DigestUtil.sha256Hex(fileName);
    }
}
