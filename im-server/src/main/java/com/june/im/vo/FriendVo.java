package com.june.im.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "好友关系响应")
public class FriendVo {
    @Schema(description = "好友关系ID", example = "1")
    private Long id;

    @Schema(description = "当前用户ID", example = "1")
    private Long userId;

    @Schema(description = "好友用户ID", example = "2")
    private Long friendId;
}
