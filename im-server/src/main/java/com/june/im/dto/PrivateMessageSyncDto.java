package com.june.im.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@Schema(description = "好友消息序号分页请求")
public class PrivateMessageSyncDto extends MessageSyncDto {

    @NotNull(message = "好友id不能为空")
    @Positive(message = "好友id必须大于0")
    private Long friendId;
}
