package com.june.im.vo;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class GroupMessageVo {

    private Long id;

    private Long senderId;

    private Long groupId;

    private Long seqNo;

    private Integer contentType;

    private String content;

    /** 当前查询用户的状态：0 未读、1 已读；本人发送的消息视为已读。 */
    private Integer status;

    private LocalDateTime sendTime;
}
