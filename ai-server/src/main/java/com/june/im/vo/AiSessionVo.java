package com.june.im.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@Schema(description = "AI 会话响应")
public class AiSessionVo {

    @Schema(description = "会话 ID", example = "1")
    private Long id;

    @Schema(description = "会话标题", example = "请帮我规划今天的工作")
    private String title;

    @Schema(description = "会话创建时间", example = "2026-10-13T10:00:00")
    private LocalDateTime createTime;

    @Schema(description = "最近一轮成功回复时间", example = "2026-10-13T10:00:05")
    private LocalDateTime updateTime;
}
