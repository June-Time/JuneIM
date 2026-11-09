package com.june.im.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;

@Data
@Schema(description = "群会话请求")
public class GroupConversationDto {

    @NotNull(message = "群id不能为空")
    @Positive(message = "群id必须大于0")
    private Long groupId;
}
