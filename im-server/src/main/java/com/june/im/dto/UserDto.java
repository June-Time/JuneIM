package com.june.im.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@Schema(description = "用户资料修改请求")
public class UserDto {

    @Size(max = 10, message = "昵称长度不能超过10位")
    @Schema(description = "昵称", example = "June")
    private String nickname;

    @Size(max = 255, message = "头像地址长度不能超过255位")
    @Schema(description = "头像地址", example = "https://example.com/avatar.png")
    private String avatar;

    @Min(value = 0, message = "性别只能是男或女")
    @Max(value = 1, message = "性别只能是男或女")
    @Schema(description = "性别，0男，1女", example = "0")
    private Integer gender;

    @Size(max = 100, message = "个性签名长度不能超过100位")
    @Schema(description = "个性签名", example = "Hello JuneIM")
    private String signature;
}
