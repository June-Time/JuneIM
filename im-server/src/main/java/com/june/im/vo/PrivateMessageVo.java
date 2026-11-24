package com.june.im.vo;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class PrivateMessageVo {

    private Long id;
    private Long senderId;
    private Long receiverId;
    private String convKey;
    private Long seqNo;
    private Integer contentType;
    private String content;
    private LocalDateTime sendTime;
}
