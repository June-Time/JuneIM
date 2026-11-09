package com.june.im.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;

@Data
@Schema(description = "好友会话请求")
public class PrivateConversationDto {

    @NotNull(message = "好友id不能为空")
    @Positive(message = "好友id必须大于0")
    private Long friendId;
}
