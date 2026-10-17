package com.june.im.ai.tool.file;

import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 按用户保存最近一小时的上传记录，独立于 AI 开关和会话记忆。
 * 映射中的列表不可变，追加与过期清理均通过 compute 原子替换。
 */
@Component
public class FileUploadMemory {

    private static final Duration RETENTION = Duration.ofHours(1);
    private static final ZoneOffset OFFSET = ZoneOffset.ofHours(8);

    private final ConcurrentHashMap<Long, List<UploadedFile>> uploadsByUser = new ConcurrentHashMap<>();

    public void add(Long userId, String fileName, String fileUrl, Long fileSize) {
        uploadsByUser.compute(userId, (id, uploads) -> {
            LocalDateTime now = LocalDateTime.now(OFFSET);
            LocalDateTime cutoff = now.minus(RETENTION);
            List<UploadedFile> files = uploads == null ? new ArrayList<>() : new ArrayList<>(uploads);
            files.removeIf(file -> !file.uploadTime().isAfter(cutoff));
            // 最新记录放在前面，上传时间相同时也优先返回本次上传。
            files.add(0, new UploadedFile(fileName, fileUrl, fileSize, now));
            return List.copyOf(files);
        });
    }

    public List<UploadedFile> get(Long userId) {
        List<UploadedFile> files = uploadsByUser.computeIfPresent(userId, (id, uploads) -> {
            LocalDateTime cutoff = LocalDateTime.now(OFFSET).minus(RETENTION);
            List<UploadedFile> activeFiles = uploads.stream()
                    .filter(file -> file.uploadTime().isAfter(cutoff))
                    .toList();
            return activeFiles.isEmpty() ? null : activeFiles;
        });
        return files == null ? List.of() : files;
    }

    public record UploadedFile(String fileName, String fileUrl, Long fileSize, LocalDateTime uploadTime) {
    }
}
