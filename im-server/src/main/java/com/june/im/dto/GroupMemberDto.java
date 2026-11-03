package com.june.im.dto;

import jakarta.validation.constraints.NotNull;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "添加群成员请求")
public class GroupMemberDto {
    @NotNull(message = "群ID不能为空")
    @Schema(description = "群ID", example = "1")
    private Long groupId;

    @NotNull(message = "用户ID不能为空")
    @Schema(description = "要添加的用户ID", example = "2")
    private Long userId;
}
