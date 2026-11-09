package com.june.im.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@Schema(description = "群消息序号分页请求")
public class GroupMessageSyncDto extends MessageSyncDto {

    @NotNull(message = "群id不能为空")
    @Positive(message = "群id必须大于0")
    private Long groupId;
}
