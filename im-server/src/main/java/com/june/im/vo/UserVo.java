package com.june.im.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "用户资料响应")
public class UserVo {
    /**
     * 用户主键ID
     */
    @Schema(description = "用户ID", example = "1")
    private Long userId;

    /**
     * 用户名
     */
    @Schema(description = "用户名", example = "june")
    private String username;

    /**
     * 用户昵称
     */
    @Schema(description = "昵称", example = "June")
    private String nickname;

    /**
     * 头像地址
     */
    @Schema(description = "头像地址", example = "https://example.com/avatar.png")
    private String avatar;

    /**
     * 性别：0男，1女
     */
    @Schema(description = "性别", example = "0")
    private Integer gender;

    /**
     * 个性签名
     */
    @Schema(description = "个性签名", example = "Hello JuneIM")
    private String signature;
}
