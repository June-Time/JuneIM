package com.june.im.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "修改密码请求")
public class PasswordDto {
    @NotBlank(message = "密码不能为空")
    @Size(min = 6, max = 16, message = "密码长度必须在6到16位之间")
    @Schema(description = "旧密码", example = "123456")
    private String oldPassword;

    @NotBlank(message = "密码不能为空")
    @Size(min = 6, max = 16, message = "密码长度必须在6到16位之间")
    @Schema(description = "新密码", example = "abcdef")
    private String newPassword;

    @NotBlank(message = "密码不能为空")
    @Size(min = 6, max = 16, message = "密码长度必须在6到16位之间")
    @Schema(description = "确认新密码", example = "abcdef")
    private String confirmPassword;
}
