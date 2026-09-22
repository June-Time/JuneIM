package com.june.im.model.message;

import lombok.AllArgsConstructor;

@AllArgsConstructor
public enum MessageStatusType {

    UNREAD(0, "未读"),

    READ(1, "已读");

    private final Integer code;

    private final String description;

    public static MessageStatusType fromCode(Integer code){
        for (MessageStatusType messageStatusType : MessageStatusType.values()) {
            if (messageStatusType.code.equals(code)) {
                return messageStatusType;
            }
        }
        return null;
    }

    public Integer code(){
        return this.code;
    }
}
