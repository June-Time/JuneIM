package com.june.im.common.util;

import org.springframework.stereotype.Component;

public class FileUtil {

    public static String getFileExtension(String fileName){
        return fileName.substring(fileName.lastIndexOf(".") + 1);
    }
}
