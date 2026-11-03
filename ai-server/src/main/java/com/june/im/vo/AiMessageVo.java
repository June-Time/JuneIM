package com.june.im.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@Schema(description = "AI 会话消息响应")
public class AiMessageVo {

    @Schema(description = "消息 ID", example = "1")
    private Long id;

    @Schema(description = "消息角色", allowableValues = {"user", "assistant"}, example = "assistant")
    private String role;

    @Schema(description = "消息正文", example = "你好，我们可以先列出今天需要完成的工作。")
    private String content;

    @Schema(description = "消息时间", example = "2026-10-13T10:00:05")
    private LocalDateTime createTime;
}
