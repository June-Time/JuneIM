package com.june.im.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "AI 对话响应")
public class AiChatVo {

    @Schema(description = "会话 ID", example = "1")
    private Long sessionId;

    @Schema(description = "本轮已保存的用户消息")
    private AiMessageVo userMessage;

    @Schema(description = "本轮已保存的 AI 回复")
    private AiMessageVo assistantMessage;
}
