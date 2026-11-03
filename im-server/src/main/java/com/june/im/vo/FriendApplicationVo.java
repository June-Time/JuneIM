package com.june.im.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "好友申请响应")
public class FriendApplicationVo {
    @Schema(description = "好友申请ID", example = "1")
    private Long id;

    @Schema(description = "申请人用户ID", example = "2")
    private Long applicantId;

    @Schema(description = "接收人用户ID", example = "1")
    private Long receiverId;

    @Schema(description = "申请备注", example = "我是June")
    private String applyMessage;

    @Schema(description = "申请状态，0待处理，1已同意，2已拒绝", example = "0")
    private Integer status;

    @Schema(description = "是否已读，0未读，1已读", example = "0")
    private Integer isRead;

    @Schema(description = "申请创建时间")
    private LocalDateTime createTime;
}
