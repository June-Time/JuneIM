package com.june.im.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Schema(description = "刷新令牌响应")
public class RefreshVo {
    @Schema(description = "新的访问令牌")
    private String accessToken;

    @Schema(description = "新的刷新令牌")
    private String refreshToken;
}
