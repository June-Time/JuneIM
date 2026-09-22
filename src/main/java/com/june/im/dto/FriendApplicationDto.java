package com.june.im.dto;

import jakarta.validation.constraints.NotNull;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import org.hibernate.validator.constraints.Length;

@Data
@Schema(description = "好友申请请求")
public class FriendApplicationDto {
    @NotNull(message = "接收者ID不能为空")
    @Schema(description = "接收申请的用户ID", example = "2")
    private Long receiverId;

    @Length(max = 100, message = "内容长度不得大于100")
    @Schema(description = "申请备注", example = "我是June")
    private String applyMessage;
}
