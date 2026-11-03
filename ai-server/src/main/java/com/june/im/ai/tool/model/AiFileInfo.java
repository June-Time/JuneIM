package com.june.im.ai.tool.model;

/**
 * 提供给 AI 的上传文件资料，不包含文件正文。
 */
public record AiFileInfo(
        String fileName,
        String fileUrl,
        Long fileSize,
        String uploadTime
) {
}
