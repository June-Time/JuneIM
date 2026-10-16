package com.june.im.ai.tool.knowledge;

/**
 * 知识库检索片段；序号从 1 开始，不代表 Word 页码。
 */
public record AiKnowledgeChunk(String fileName, int chunkIndex, String content, Double score) {
}
