package com.june.im.model.message;

import lombok.AllArgsConstructor;

/** 阅读状态，与客户端发送进度、MQ 发布状态和本地网络写出结果分别维护。 */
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
