package com.june.im.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@Schema(description = "好友消息已读请求")
public class PrivateMessageReadDto extends PrivateConversationDto {

    @NotNull(message = "已读消息id不能为空")
    @Positive(message = "已读消息id必须大于0")
    @Schema(description = "本次实际阅读到的消息ID，服务端不会自动替换为最新消息")
    private Long messageId;
}
