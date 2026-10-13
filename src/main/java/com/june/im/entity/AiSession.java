package com.june.im.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("im_ai_session")
@Schema(description = "AI 会话")
public class AiSession {

    @TableId(value = "id", type = IdType.AUTO)
    @Schema(description = "会话 ID")
    private Long id;

    @Schema(description = "所属用户 ID")
    private Long userId;

    @Schema(description = "会话标题")
    private String title;

    @Schema(description = "会话创建时间")
    private LocalDateTime createTime;

    @Schema(description = "最近一轮成功回复时间")
    private LocalDateTime updateTime;
}
