package com.june.im.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "更新群聊请求")
public class GroupUpdateDto {
    @NotNull(message = "群组ID不能为空")
    @Schema(description = "群ID", example = "1")
    private Long id;

    @NotBlank(message = "群名不能为空")
    @Size(min = 4, max = 10, message = "群名长度必须在4到10位之间")
    @Schema(description = "群名称", example = "JuneIM交流群")
    private String groupName;

    @Size(max = 255, message = "头像地址长度不能超过255位")
    @Schema(description = "群头像地址", example = "https://example.com/group.png")
    private String avatar;

    @Size(max = 100, message = "群描述长度不能超过100位")
    @Schema(description = "群简介", example = "JuneIM项目交流群")
    private String description;
}
