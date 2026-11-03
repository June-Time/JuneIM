package com.june.im.vo;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class HandleFriendApplicationDto {
    @NotNull(message = "处理结果不能为空")
    private Integer status;
}
