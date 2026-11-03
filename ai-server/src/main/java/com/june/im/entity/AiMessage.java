package com.june.im.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("im_ai_message")
@Schema(description = "AI 会话消息")
public class AiMessage {

    @TableId(value = "id", type = IdType.AUTO)
    @Schema(description = "消息 ID")
    private Long id;

    @Schema(description = "所属会话 ID")
    private Long sessionId;

    @Schema(description = "消息角色", allowableValues = {"user", "assistant"})
    private String role;

    @Schema(description = "消息正文")
    private String content;

    @Schema(description = "消息时间")
    private LocalDateTime createTime;
}
