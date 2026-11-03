package com.june.im.model.message;

import lombok.AllArgsConstructor;

@AllArgsConstructor
public enum MessageType {

    LOGIN(0, "登录消息"),

    HEARTBEAT(1, "心跳消息"),

    PRIVATE_MESSAGE(2, "私聊消息"),

    GROUP_MESSAGE(3, "群聊消息");

    private final Integer code;

    private final String description;

    public static MessageType fromCode(Integer code){
        for (MessageType messageType : MessageType.values()) {
            if (messageType.code.equals(code)) {
                return messageType;
            }
        }
        return null;
    }

    public Integer code(){
        return this.code;
    }
}
