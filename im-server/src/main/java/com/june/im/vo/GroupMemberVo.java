package com.june.im.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "群成员响应")
public class GroupMemberVo {
    @Schema(description = "群成员关系ID", example = "1")
    private Long id;

    @Schema(description = "群ID", example = "1")
    private Long groupId;

    @Schema(description = "用户ID", example = "2")
    private Long userId;

    @Schema(description = "成员角色，0群主，1普通成员", example = "1")
    private Integer role;

    @Schema(description = "群内昵称", example = "June")
    private String groupNickname;
}
