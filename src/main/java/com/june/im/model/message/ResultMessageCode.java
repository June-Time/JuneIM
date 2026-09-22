package com.june.im.model.message;

import lombok.AllArgsConstructor;

@AllArgsConstructor
public enum ResultMessageCode {
    SUCCESS(0, "成功"),

    NOT_ONLINE(1, "失败"),

    ERROR(2, "发生错误");

    private final Integer code;

    private final String description;

    public static ResultMessageCode fromCode(Integer code){
        for (ResultMessageCode resultMessageCode : ResultMessageCode.values()) {
            if (resultMessageCode.code.equals(code)) {
                return resultMessageCode;
            }
        }
        return null;
    }

    public Integer code(){
        return this.code;
    }

}
