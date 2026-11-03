package com.june.im.common.result;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@AllArgsConstructor
@NoArgsConstructor
@Schema(description = "分页响应")
public class PageResult {
    @Schema(description = "总记录数", example = "20")
    private long total;

    @Schema(description = "当前页数据列表")
    private List pageList;
}
