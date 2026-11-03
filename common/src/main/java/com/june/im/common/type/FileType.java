package com.june.im.common.type;

import lombok.AllArgsConstructor;

@AllArgsConstructor
public enum FileType {

    FILE(0, "file"),

    IMAGE(1, "image");

    private final Integer code;

    private final String description;

    public static FileType fromCode(Integer code){
        for (FileType fileType : FileType.values()) {
            if (fileType.code.equals(code)) {
                return fileType;
            }
        }
        return null;
    }

    public static String getDescription(FileType fileType){
        return fileType.description;
    }

    public Integer code(){
        return this.code;
    }
}
