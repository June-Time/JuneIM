package com.june.im.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
@Schema(description = "AI 对话请求")
public class AiChatDto {

    @Schema(description = "会话 ID，不传则创建新会话", example = "1")
    private Long sessionId;

    @NotBlank(message = "消息内容不能为空")
    @Size(max = 4000, message = "消息内容长度不能超过4000")
    @Schema(description = "本轮用户消息", example = "你好，请帮我规划今天的工作")
    private String content;
}
