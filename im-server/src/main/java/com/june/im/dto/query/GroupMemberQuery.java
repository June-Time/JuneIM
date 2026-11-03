package com.june.im.dto.query;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "群成员分页查询")
public class GroupMemberQuery {
    @NotNull(message = "群组id不能为空")
    @Schema(description = "群ID", example = "1")
    private Long groupId;

    @Min(value = 1, message = "页码不能为空")
    @Schema(description = "页码，从1开始", example = "1")
    private int pageNum;

    @Min(value = 1, message = "页大小不能为空")
    @Schema(description = "每页数量", example = "10")
    private int pageSize;
}
