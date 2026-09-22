package com.june.im.dto;

import jakarta.validation.constraints.NotNull;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "踢出群成员请求")
public class GroupMemberDeleteDto {
    @NotNull(message = "群组id不能为空")
    @Schema(description = "群ID", example = "1")
    private Long groupId;

    @NotNull(message = "被踢用户id不能为空")
    @Schema(description = "被踢出的用户ID", example = "2")
    private Long kickedUserId;
}
