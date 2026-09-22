package com.june.im.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import org.hibernate.validator.constraints.Length;

@Data
@Schema(description = "发送私聊消息请求")
public class PrivateMessageDto {

    @NotNull(message = "接收用户id不可为空")
    @Schema(description = "接收方用户ID", example = "2")
    private Long receiverId;

    @NotNull(message = "消息类型不可为空")
    @Schema(description = "消息内容类型，当前主要使用文本类型", example = "1")
    private Integer contentType;

    //TODO 消息类型待以后扩展
    //消息类型 0:文字
    @Length(max = 1024, message = "内容长度不得大于1024")
    @NotEmpty(message = "发送内容不可为空")
    @Schema(description = "消息内容", example = "你好")
    private String content;
}
