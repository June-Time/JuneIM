package com.june.im.model.event;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class PrivateMessageEvent {

    private Long id;

    private Long senderId;

    private Long receiverId;

    private Integer contentType;

    private String content;

    private Integer status;

    private LocalDateTime sendTime;
}
