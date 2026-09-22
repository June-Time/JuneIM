package com.june.im.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "群聊详情响应")
public class GroupVo {
    @Schema(description = "群ID", example = "1")
    private Long id;

    @Schema(description = "群名称", example = "JuneIM交流群")
    private String groupName;

    @Schema(description = "群头像地址", example = "https://example.com/group.png")
    private String avatar;

    @Schema(description = "群简介", example = "JuneIM项目交流群")
    private String description;

    @Schema(description = "群主用户ID", example = "1")
    private Long ownerId;

    @Schema(description = "群成员数量", example = "3")
    private int memberCount;
}
