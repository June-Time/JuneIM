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

    private LocalDateTime sendTime;
}
