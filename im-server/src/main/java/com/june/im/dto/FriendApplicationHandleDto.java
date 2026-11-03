package com.june.im.dto;

import jakarta.validation.constraints.NotNull;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "处理好友申请请求")
public class FriendApplicationHandleDto {
    @NotNull(message = "申请者ID不能为空")
    @Schema(description = "申请人用户ID", example = "2")
    private Long applicantId;

    @NotNull(message = "状态参数不能为空")
    @Schema(description = "处理状态，1同意，2拒绝", example = "1")
    private Integer status;
}
